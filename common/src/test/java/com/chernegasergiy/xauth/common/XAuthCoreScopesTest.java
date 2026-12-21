package com.chernegasergiy.xauth.common;

import com.chernegasergiy.xauth.common.auth.ActionType;
import com.chernegasergiy.xauth.common.auth.LoginType;
import com.chernegasergiy.xauth.common.config.ConfigSource;
import com.chernegasergiy.xauth.common.daemon.protocol.CommandType;
import com.chernegasergiy.xauth.common.daemon.protocol.EventType;
import com.chernegasergiy.xauth.common.platform.Platform;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.platform.TaskHandle;
import com.chernegasergiy.xauth.common.platform.XAuthEventBus;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class XAuthCoreScopesTest {

    @TempDir
    Path tempDir;

    @Test
    void emitsEmptyScopeDataResponseWhenNoScopesResolved() throws Exception {
        JsonObject responseEvent = runFetchScopes(Map.of(), "req-empty", List.of("economy:balance"));
        assertEquals(EventType.SCOPE_DATA_RESPONSE.code(), responseEvent.get("type").getAsInt());
        assertEquals("steve", responseEvent.get("username").getAsString());

        JsonObject payload = JsonParser.parseString(responseEvent.get("payload").getAsString()).getAsJsonObject();
        assertEquals("req-empty", payload.get("request_id").getAsString());
        assertTrue(payload.get("data").isJsonObject());
        assertEquals(0, payload.getAsJsonObject("data").size());
    }

    @Test
    void emitsResolvedScopeDataResponse() throws Exception {
        JsonObject responseEvent = runFetchScopes(
                Map.of("economy:balance", 42.5),
                "req-balance",
                List.of("economy:balance")
        );
        assertEquals(EventType.SCOPE_DATA_RESPONSE.code(), responseEvent.get("type").getAsInt());
        assertEquals("steve", responseEvent.get("username").getAsString());

        JsonObject payload = JsonParser.parseString(responseEvent.get("payload").getAsString()).getAsJsonObject();
        assertEquals("req-balance", payload.get("request_id").getAsString());
        assertEquals(42.5, payload.getAsJsonObject("data").get("economy:balance").getAsDouble());
    }

    private JsonObject runFetchScopes(Map<String, Object> resolved, String requestId, List<String> scopes)
            throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(5000);
            CompletableFuture<String> responseLine = CompletableFuture.supplyAsync(() -> {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(5000);
                    BufferedReader reader = new BufferedReader(
                            new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                    BufferedWriter writer = new BufferedWriter(
                            new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

                    // Consume initial SERVER_START event.
                    assertNotNull(reader.readLine());

                    JsonObject fetchPayload = new JsonObject();
                    fetchPayload.addProperty("request_id", requestId);
                    JsonArray scopesArray = new JsonArray();
                    scopes.forEach(scopesArray::add);
                    fetchPayload.add("scopes", scopesArray);

                    JsonObject command = new JsonObject();
                    command.addProperty("type", CommandType.FETCH_SCOPES.code());
                    command.addProperty("target_username", "steve");
                    command.addProperty("payload", fetchPayload.toString());

                    JsonObject envelope = new JsonObject();
                    envelope.add("command", command);

                    writer.write(envelope.toString());
                    writer.write('\n');
                    writer.flush();

                    return reader.readLine();
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });

            XAuthEventBus eventBus = new XAuthEventBus() {
                @Override
                public String callPreAuthenticate(PlatformPlayer player, LoginType loginType) {
                    return null;
                }

                @Override
                public void callAuthenticate(PlatformPlayer player, LoginType loginType) {}

                @Override
                public void callRegister(PlatformPlayer player) {}

                @Override
                public void callAuthenticationFailed(PlatformPlayer player, int failedAttempts) {}

                @Override
                public void callDeauthenticate(PlatformPlayer player, boolean quit) {}

                @Override
                public boolean callAuthAction(PlatformPlayer player, ActionType actionType) {
                    return false;
                }

                @Override
                public CompletableFuture<Map<String, Object>> callFetchScopes(
                        String username, PlatformPlayer player, String reqId, List<String> requestedScopes) {
                    return CompletableFuture.completedFuture(resolved);
                }
            };

            ConfigSource config = Map.<String, Object>of(
                    "xauthd.rpc_address", "127.0.0.1:" + server.getLocalPort(),
                    "xauthd.server_id", "test-java"
            )::get;

            XAuthCore core = new XAuthCore(stubPlatform(tempDir, eventBus, config), config);
            core.start();
            try {
                String line = responseLine.get(5, TimeUnit.SECONDS);
                assertNotNull(line);
                return JsonParser.parseString(line).getAsJsonObject().getAsJsonObject("event");
            } finally {
                core.stop();
            }
        }
    }

    private static Platform stubPlatform(Path dataFolder, XAuthEventBus eventBus, ConfigSource config) {
        return new Platform() {
            @Override
            public void log(Level level, String message) {}

            @Override
            public Executor mainThread() {
                return Runnable::run;
            }

            @Override
            public TaskHandle runLater(Runnable task, long delaySeconds) {
                return () -> {};
            }

            @Override
            public PlatformPlayer getPlayerExact(String name) {
                return null;
            }

            @Override
            public Collection<? extends PlatformPlayer> getOnlinePlayers() {
                return List.of();
            }

            @Override
            public Path dataFolder() {
                return dataFolder;
            }

            @Override
            public ConfigSource reloadConfig() {
                return config;
            }

            @Override
            public void protect(PlatformPlayer player) {}

            @Override
            public void restore(PlatformPlayer player) {}

            @Override
            public void refreshVisibility(PlatformPlayer player) {}

            @Override
            public void sendTitle(PlatformPlayer player, String title, String subtitle, int staySeconds) {}

            @Override
            public void clearTitle(PlatformPlayer player) {}

            @Override
            public XAuthEventBus events() {
                return eventBus;
            }
        };
    }
}
