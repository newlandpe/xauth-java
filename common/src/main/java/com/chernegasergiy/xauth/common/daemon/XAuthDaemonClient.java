package com.chernegasergiy.xauth.common.daemon;

import com.chernegasergiy.xauth.common.config.XAuthConfig;
import com.chernegasergiy.xauth.common.daemon.protocol.AuthErrorCode;
import com.chernegasergiy.xauth.common.daemon.protocol.AuthStepResponse;
import com.chernegasergiy.xauth.common.daemon.protocol.CoreCommand;
import com.chernegasergiy.xauth.common.daemon.protocol.EndSessionResponse;
import com.chernegasergiy.xauth.common.daemon.protocol.EventType;
import com.chernegasergiy.xauth.common.daemon.protocol.ForcePasswordChangeResponse;
import com.chernegasergiy.xauth.common.daemon.protocol.PlayerInfoResponse;
import com.chernegasergiy.xauth.common.daemon.protocol.SessionResponse;
import com.chernegasergiy.xauth.common.exception.AuthStepException;
import com.chernegasergiy.xauth.common.exception.DaemonUnavailableException;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;

/**
 * Single-socket TCP/TLS NDJSON-RPC client for {@code xauthd}.
 * Multiplexes RPC requests, outbound plugin events, and pushed core commands over one persistent connection.
 */
public final class XAuthDaemonClient implements AutoCloseable {

    private static final int CODE_DEADLINE_EXCEEDED = 4;
    private static final int CODE_UNAVAILABLE = 14;
    private static final Gson GSON = new Gson();

    private final XAuthConfig config;
    private final BiConsumer<Level, String> logger;
    private final String host;
    private final int port;
    private final SSLSocketFactory sslSocketFactory;

    private final AtomicLong nextId = new AtomicLong(1);
    private final Map<Long, CompletableFuture<JsonObject>> pending = new ConcurrentHashMap<>();
    private final ScheduledExecutorService timeoutScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "XAuth-RpcTimeout");
        thread.setDaemon(true);
        return thread;
    });

    private final Object writeLock = new Object();
    private volatile boolean running;
    private volatile Socket socket;
    private volatile BufferedWriter writer;
    private volatile Consumer<CoreCommand> commandHandler;
    private Thread ioThread;

    public XAuthDaemonClient(XAuthConfig config, BiConsumer<Level, String> logger) throws IOException {
        this.config = config;
        this.logger = logger;
        HostPort parsed = parseAddress(config.rpcAddress());
        this.host = parsed.host();
        this.port = parsed.port();
        this.sslSocketFactory = buildSslFactory(config.tlsCaCert());
    }

    public synchronized void start(Consumer<CoreCommand> commandHandler) {
        if (running) {
            return;
        }
        this.commandHandler = commandHandler;
        this.running = true;
        this.ioThread = new Thread(this::runLoop, "XAuth-DaemonRpc");
        this.ioThread.setDaemon(true);
        this.ioThread.start();
    }

    public CompletableFuture<AuthStepResponse> processAuthStep(
            String username, String ipAddress, String stepType, String inputData, String flowToken) {
        JsonObject params = new JsonObject();
        params.addProperty("username", username);
        params.addProperty("ip_address", ipAddress);
        params.addProperty("server_id", config.serverId());
        params.addProperty("step_type", stepType);
        params.addProperty("input_data", inputData);
        params.addProperty("flow_token", flowToken);
        return call("ProcessAuthStep", params, AuthStepResponse::fromJson);
    }

    public CompletableFuture<SessionResponse> validateSession(String sessionToken, String ipAddress) {
        JsonObject params = new JsonObject();
        params.addProperty("session_token", sessionToken);
        params.addProperty("ip_address", ipAddress);
        return call("ValidateSession", params, SessionResponse::fromJson);
    }

    public CompletableFuture<EndSessionResponse> endSession(String username, String sessionToken) {
        JsonObject params = new JsonObject();
        params.addProperty("username", username);
        params.addProperty("session_token", sessionToken);
        return call("EndSession", params, EndSessionResponse::fromJson);
    }

    public CompletableFuture<PlayerInfoResponse> getPlayerInfo(String targetUsername, String requestorId) {
        JsonObject params = new JsonObject();
        params.addProperty("target_username", targetUsername);
        params.addProperty("requestor_id", requestorId);
        return call("GetPlayerInfo", params, PlayerInfoResponse::fromJson);
    }

    public CompletableFuture<ForcePasswordChangeResponse> forcePasswordChange(String targetUsername, boolean immediateKick) {
        JsonObject params = new JsonObject();
        params.addProperty("target_username", targetUsername);
        params.addProperty("immediate_kick", immediateKick);
        return call("ForcePasswordChange", params, ForcePasswordChangeResponse::fromJson);
    }

    public void sendEvent(EventType type, String username, String ipAddress, String payload) {
        JsonObject event = new JsonObject();
        event.addProperty("server_id", config.serverId());
        event.addProperty("type", type.code());
        event.addProperty("username", username == null ? "" : username);
        event.addProperty("ip_address", ipAddress == null ? "" : ipAddress);
        event.addProperty("payload", payload == null ? "" : payload);

        JsonObject envelope = new JsonObject();
        envelope.add("event", event);

        synchronized (writeLock) {
            if (writer == null) {
                logger.accept(Level.FINE, "Dropped " + type + " event: xauthd connection is not open.");
                return;
            }
            try {
                writeLineLocked(envelope);
            } catch (IOException e) {
                logger.accept(Level.FINE, "Failed to send " + type + " event: " + e.getMessage());
                closeSocketQuietly();
            }
        }
    }

    private <T> CompletableFuture<T> call(String method, JsonObject params, Function<JsonObject, T> parser) {
        if (writer == null) {
            return CompletableFuture.failedFuture(new DaemonUnavailableException("xauthd is not connected", null));
        }

        long id = nextId.getAndIncrement();
        CompletableFuture<JsonObject> rawFuture = new CompletableFuture<>();
        pending.put(id, rawFuture);

        long timeoutSeconds = Math.max(1, config.requestTimeoutSeconds());
        ScheduledFuture<?> timeoutTask = timeoutScheduler.schedule(() -> {
            CompletableFuture<JsonObject> removed = pending.remove(id);
            if (removed != null) {
                removed.completeExceptionally(new DaemonUnavailableException(
                        "xauthd RPC " + method + " timed out after " + timeoutSeconds + "s", null));
            }
        }, timeoutSeconds, TimeUnit.SECONDS);

        rawFuture.whenComplete((ignored, error) -> timeoutTask.cancel(false));

        JsonObject envelope = new JsonObject();
        envelope.addProperty("id", id);
        envelope.addProperty("method", method);
        envelope.add("params", params);

        synchronized (writeLock) {
            if (writer == null) {
                pending.remove(id);
                timeoutTask.cancel(false);
                return CompletableFuture.failedFuture(new DaemonUnavailableException("xauthd is not connected", null));
            }
            try {
                writeLineLocked(envelope);
            } catch (IOException e) {
                pending.remove(id);
                timeoutTask.cancel(false);
                closeSocketQuietly();
                return CompletableFuture.failedFuture(
                        new DaemonUnavailableException("Failed to write RPC request to xauthd: " + e.getMessage(), e));
            }
        }

        return rawFuture.thenApply(parser);
    }

    private void runLoop() {
        while (running) {
            try {
                connectAndRead();
            } catch (IOException e) {
                if (running) {
                    logger.accept(Level.WARNING, "xauthd RPC disconnected: " + e.getMessage());
                }
            } finally {
                closeSocketQuietly();
                failAllPending(new DaemonUnavailableException("xauthd connection closed", null));
            }

            if (!running) {
                break;
            }
            long delayMillis = Math.max(1, config.reconnectIntervalSeconds()) * 1000L;
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void connectAndRead() throws IOException {
        int connectTimeoutMs = Math.min(5000, Math.max(1000, config.requestTimeoutSeconds() * 1000));
        Socket newSocket = new Socket();
        try {
            newSocket.setTcpNoDelay(true);
            newSocket.connect(new InetSocketAddress(host, port), connectTimeoutMs);
            if (sslSocketFactory != null) {
                SSLSocket sslSocket = (SSLSocket) sslSocketFactory.createSocket(newSocket, host, port, true);
                sslSocket.startHandshake();
                newSocket = sslSocket;
            }
        } catch (IOException e) {
            try {
                newSocket.close();
            } catch (IOException ignored) {
            }
            throw e;
        }

        BufferedWriter newWriter = new BufferedWriter(
                new OutputStreamWriter(newSocket.getOutputStream(), StandardCharsets.UTF_8));
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(newSocket.getInputStream(), StandardCharsets.UTF_8));

        synchronized (writeLock) {
            if (!running) {
                try {
                    newSocket.close();
                } catch (IOException ignored) {
                }
                return;
            }
            this.socket = newSocket;
            this.writer = newWriter;
        }

        String startPayload = "";
        if (!config.rpcSecret().isEmpty()) {
            JsonObject auth = new JsonObject();
            auth.addProperty("secret", config.rpcSecret());
            startPayload = GSON.toJson(auth);
        }
        sendEvent(EventType.SERVER_START, "", "", startPayload);

        String line;
        while (running && (line = reader.readLine()) != null) {
            if (line.isBlank()) {
                continue;
            }
            handleIncomingLine(line);
        }
    }

    private void handleIncomingLine(String line) {
        JsonObject msg;
        try {
            msg = JsonParser.parseString(line).getAsJsonObject();
        } catch (RuntimeException e) {
            logger.accept(Level.WARNING, "Ignored malformed NDJSON-RPC message: " + e.getMessage());
            return;
        }

        if (msg.has("command") && msg.get("command").isJsonObject()) {
            CoreCommand command = CoreCommand.fromJson(msg.getAsJsonObject("command"));
            Consumer<CoreCommand> handler = this.commandHandler;
            if (command != null && handler != null) {
                handler.accept(command);
            }
            return;
        }

        if (!msg.has("id") || msg.get("id").isJsonNull()) {
            return;
        }

        long id = msg.get("id").getAsLong();
        CompletableFuture<JsonObject> future = pending.remove(id);
        if (future == null) {
            return;
        }

        if (msg.has("error") && msg.get("error").isJsonObject()) {
            JsonObject error = msg.getAsJsonObject("error");
            int code = error.has("code") && !error.get("code").isJsonNull() ? error.get("code").getAsInt() : 13;
            String message = error.has("message") && !error.get("message").isJsonNull()
                    ? error.get("message").getAsString()
                    : "RPC error " + code;
            if (code == CODE_UNAVAILABLE || code == CODE_DEADLINE_EXCEEDED) {
                future.completeExceptionally(new DaemonUnavailableException(message, null));
            } else {
                future.completeExceptionally(new AuthStepException(message, code, AuthErrorCode.AUTH_ERROR_NONE));
            }
            return;
        }

        JsonObject result = msg.has("result") && msg.get("result").isJsonObject()
                ? msg.getAsJsonObject("result")
                : new JsonObject();
        future.complete(result);
    }

    private void writeLineLocked(JsonObject envelope) throws IOException {
        writer.write(GSON.toJson(envelope));
        writer.write('\n');
        writer.flush();
    }

    private void closeSocketQuietly() {
        Socket toClose;
        synchronized (writeLock) {
            toClose = this.socket;
            this.socket = null;
            this.writer = null;
        }
        if (toClose != null) {
            try {
                toClose.close();
            } catch (IOException ignored) {
            }
        }
    }

    private void failAllPending(DaemonUnavailableException error) {
        for (Map.Entry<Long, CompletableFuture<JsonObject>> entry : pending.entrySet()) {
            if (pending.remove(entry.getKey(), entry.getValue())) {
                entry.getValue().completeExceptionally(error);
            }
        }
    }

    @Override
    public void close() {
        Thread threadToJoin;
        synchronized (this) {
            if (!running) {
                timeoutScheduler.shutdownNow();
                return;
            }
            sendEvent(EventType.SERVER_STOP, "", "", "");
            running = false;
            threadToJoin = this.ioThread;
        }
        timeoutScheduler.shutdownNow();
        closeSocketQuietly();
        if (threadToJoin != null) {
            threadToJoin.interrupt();
            try {
                threadToJoin.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        failAllPending(new DaemonUnavailableException("xauthd client closed", null));
    }

    private static SSLSocketFactory buildSslFactory(String caCertPath) throws IOException {
        if (caCertPath == null || caCertPath.isBlank()) {
            return null;
        }
        try (InputStream in = new FileInputStream(caCertPath)) {
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            Collection<? extends Certificate> certs = factory.generateCertificates(in);
            KeyStore trustStore = KeyStore.getInstance(KeyStore.getDefaultType());
            trustStore.load(null, null);
            int index = 0;
            for (Certificate cert : certs) {
                trustStore.setCertificateEntry("xauthd-ca-" + index++, cert);
            }
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(trustStore);
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, tmf.getTrustManagers(), null);
            return sslContext.getSocketFactory();
        } catch (GeneralSecurityException e) {
            throw new IOException("Failed to load TLS CA certificate from " + caCertPath + ": " + e.getMessage(), e);
        }
    }

    private static HostPort parseAddress(String address) {
        String trimmed = address.trim();
        int sep = trimmed.lastIndexOf(':');
        if (sep <= 0 || sep == trimmed.length() - 1) {
            throw new IllegalArgumentException("Invalid xauthd RPC address (expected host:port): " + address);
        }
        String host = trimmed.substring(0, sep);
        if (host.startsWith("[") && host.endsWith("]") && host.length() > 2) {
            host = host.substring(1, host.length() - 1);
        }
        int port = Integer.parseInt(trimmed.substring(sep + 1));
        return new HostPort(host, port);
    }

    private record HostPort(String host, int port) {
    }
}
