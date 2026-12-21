package com.chernegasergiy.xauth.common.daemon;

import com.chernegasergiy.xauth.common.config.XAuthConfig;
import com.chernegasergiy.xauth.common.daemon.protocol.EventType;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

final class XAuthDaemonClientTest {

    @Test
    void sendsSecretInServerStartPayloadWhenConfigured() throws Exception {
        JsonObject event = captureServerStart("s3cr3t");
        assertEquals("test-server", event.get("server_id").getAsString());
        assertEquals(EventType.SERVER_START.code(), event.get("type").getAsInt());

        JsonObject payload = JsonParser.parseString(event.get("payload").getAsString()).getAsJsonObject();
        assertEquals("s3cr3t", payload.get("secret").getAsString());
    }

    @Test
    void sendsEmptyServerStartPayloadWhenSecretUnset() throws Exception {
        JsonObject event = captureServerStart("");
        assertEquals("test-server", event.get("server_id").getAsString());
        assertEquals(EventType.SERVER_START.code(), event.get("type").getAsInt());
        assertEquals("", event.get("payload").getAsString());
    }

    private static JsonObject captureServerStart(String secret) throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(5000);
            CompletableFuture<String> lineFuture = CompletableFuture.supplyAsync(() -> {
                try (Socket client = server.accept()) {
                    client.setSoTimeout(5000);
                    BufferedReader reader = new BufferedReader(
                            new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
                    return reader.readLine();
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });

            Map<String, Object> values = Map.of(
                    "xauthd.rpc_address", "127.0.0.1:" + server.getLocalPort(),
                    "xauthd.server_id", "test-server",
                    "xauthd.rpc_secret", secret
            );
            XAuthConfig config = XAuthConfig.load(values::get);
            try (XAuthDaemonClient client = new XAuthDaemonClient(config, (level, message) -> {})) {
                client.start(command -> {});
                String line = lineFuture.get(5, TimeUnit.SECONDS);
                assertNotNull(line);
                return JsonParser.parseString(line).getAsJsonObject().getAsJsonObject("event");
            }
        }
    }
}
