package com.chernegasergiy.xauth.common.session;

import com.chernegasergiy.xauth.common.platform.Platform;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Persists xauthd session JWTs by lowercase username in {@code sessions.json},
 * so auto-login can call {@code ValidateSession} across server restarts.
 */
public final class SessionTokenStore {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type TOKENS_TYPE = new TypeToken<Map<String, String>>() {}.getType();

    private final Path file;
    private final Platform platform;
    private final Map<String, String> tokens = new ConcurrentHashMap<>();

    public SessionTokenStore(Path file, Platform platform) {
        this.file = file;
        this.platform = platform;
        load();
    }

    public String get(String username) {
        return tokens.get(key(username));
    }

    public void set(String username, String token) {
        if (!token.equals(tokens.put(key(username), token))) {
            save();
        }
    }

    public void remove(String username) {
        if (tokens.remove(key(username)) != null) {
            save();
        }
    }

    private void load() {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            Map<String, String> data = GSON.fromJson(reader, TOKENS_TYPE);
            if (data != null) {
                data.forEach((name, token) -> {
                    if (name != null && token != null && !token.isEmpty()) {
                        tokens.put(key(name), token);
                    }
                });
            }
        } catch (IOException | JsonParseException e) {
            platform.log(Level.WARNING, "Failed to read sessions.json, starting empty: " + e.getMessage());
        }
    }

    private synchronized void save() {
        try {
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temporary, GSON.toJson(new TreeMap<>(tokens)));
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            platform.log(Level.SEVERE, "Failed to write sessions.json: " + e.getMessage());
        }
    }

    private static String key(String username) {
        return username.toLowerCase(Locale.ROOT);
    }
}
