package com.chernegasergiy.xauth.common;

import com.chernegasergiy.xauth.common.auth.ActionType;
import com.chernegasergiy.xauth.common.auth.AuthenticationFlowManager;
import com.chernegasergiy.xauth.common.auth.AuthenticationService;
import com.chernegasergiy.xauth.common.auth.KickTimer;
import com.chernegasergiy.xauth.common.command.XAuthCommands;
import com.chernegasergiy.xauth.common.config.ConfigSource;
import com.chernegasergiy.xauth.common.config.XAuthConfig;
import com.chernegasergiy.xauth.common.daemon.DaemonStream;
import com.chernegasergiy.xauth.common.daemon.XAuthDaemonClient;
import com.chernegasergiy.xauth.common.form.FormManager;
import com.chernegasergiy.xauth.common.geoip.GeoIpFilter;
import com.chernegasergiy.xauth.common.i18n.Translator;
import com.chernegasergiy.xauth.common.platform.Platform;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.session.SessionTokenStore;
import com.chernegasergiy.xauth.common.daemon.protocol.CoreCommand;
import com.chernegasergiy.xauth.common.daemon.protocol.EventType;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

/**
 * Wires the shared XAuth services together. Each platform adapter creates one instance,
 * forwards its server events to the {@code handle*} methods, and implements {@link Platform}.
 */
public final class XAuthCore {

    private static final Gson GSON = new Gson();

    private final Platform platform;
    private volatile XAuthConfig config;
    private volatile Translator translator;
    private final XAuthDaemonClient daemon;
    private final SessionTokenStore sessionTokens;
    private final KickTimer kickTimer;
    private final AuthenticationService auth;
    private final AuthenticationFlowManager flow;
    private final FormManager forms;
    private final XAuthCommands commands;
    private final GeoIpFilter geoIp;
    private final DaemonStream stream;

    public XAuthCore(Platform platform, ConfigSource configSource) throws IOException {
        this.platform = platform;
        this.config = XAuthConfig.load(configSource);
        this.translator = new Translator(config.language());
        this.daemon = new XAuthDaemonClient(config, platform::log);
        this.sessionTokens = new SessionTokenStore(platform.dataFolder().resolve("sessions.json"), platform);
        this.kickTimer = new KickTimer(this);
        this.auth = new AuthenticationService(this);
        this.flow = new AuthenticationFlowManager(this);
        this.forms = new FormManager(this);
        this.commands = new XAuthCommands(this);
        this.geoIp = new GeoIpFilter(this);
        this.stream = new DaemonStream(this, this::handleCoreCommand);
    }

    public void start() {
        stream.start();
    }

    public void stop() {
        stream.stop();
        daemon.close();
    }

    /**
     * Reloads {@code config.yml}. The xauthd address, server ID, and TLS settings apply after a restart.
     */
    public void reload() {
        config = XAuthConfig.load(platform.reloadConfig());
        translator = new Translator(config.language());
        for (PlatformPlayer player : platform.getOnlinePlayers()) {
            platform.refreshVisibility(player);
        }
    }

    public boolean isIpLimitExceeded(String ipAddress) {
        int limit = config.maxJoinsPerIp();
        if (limit <= 0) {
            return false;
        }
        long connections = platform.getOnlinePlayers().stream()
                .filter(player -> player.getAddress().equals(ipAddress))
                .count();
        return connections >= limit;
    }

    public void handleJoin(PlatformPlayer player) {
        stream.send(EventType.PLAYER_JOIN, player.getName(), player.getAddress(), "");
        if (!auth.isAuthenticated(player)) {
            flow.startFlow(player);
        }
    }

    public void handleQuit(PlatformPlayer player) {
        flow.clearFlow(player);
        auth.handleQuit(player);
        stream.send(EventType.PLAYER_QUIT, player.getName(), "", "");
    }

    /**
     * @return {@code true} when the platform should cancel the player's action.
     */
    public boolean shouldCancel(PlatformPlayer player, ActionType type) {
        if (auth.isAuthenticated(player)) {
            return false;
        }
        if (!config.isAllowed(type)) {
            return true;
        }
        return platform.events().callAuthAction(player, type);
    }

    /**
     * @param commandLine the command as typed, with or without the leading slash.
     * @return {@code true} when the player may run the command.
     */
    public boolean isCommandAllowed(PlatformPlayer player, String commandLine) {
        if (auth.isAuthenticated(player)) {
            return true;
        }
        String line = commandLine.startsWith("/") ? commandLine.substring(1) : commandLine;
        String command = line.split(" ", 2)[0].toLowerCase(Locale.ROOT);
        if (config.allowedCommands().contains(command)) {
            return true;
        }
        return platform.events().callAuthAction(player, ActionType.COMMAND);
    }

    public void sendTitle(PlatformPlayer player, String key, int staySeconds) {
        String titleKey = "titles." + key + ".title";
        if (!config.titlesEnabled() || !translator.has(titleKey)) {
            return;
        }
        platform.sendTitle(player,
                translator.translate(player, titleKey),
                translator.translate(player, "titles." + key + ".subtitle"),
                staySeconds);
    }

    private void handleCoreCommand(CoreCommand command) {
        PlatformPlayer player = platform.getPlayerExact(command.targetUsername());
        if (player == null || !player.isOnline()) {
            return;
        }
        String payload = command.payload();
        switch (command.type()) {
            case KICK_PLAYER -> player.kick(payload.isEmpty() ? "Disconnected by xauthd." : payload);
            case SEND_MESSAGE -> {
                if (!payload.isEmpty()) {
                    player.sendMessage(payload);
                }
            }
            case REQUIRE_REAUTH -> {
                auth.deauthenticate(player);
                sessionTokens.remove(player.getName());
                if (!payload.isEmpty()) {
                    player.sendMessage("§e" + payload);
                }
                flow.startFlow(player);
            }
            case FETCH_SCOPES -> handleFetchScopes(player, payload);
            case FORCE_STATE_SYNC -> platform.log(Level.FINE, "Received FORCE_STATE_SYNC for " + player.getName() + ".");
            default -> {
            }
        }
    }

    private void handleFetchScopes(PlatformPlayer player, String payload) {
        String requestId;
        List<String> scopes = new ArrayList<>();
        try {
            JsonObject request = JsonParser.parseString(payload).getAsJsonObject();
            requestId = request.get("request_id").getAsString();
            if (request.has("scopes") && request.get("scopes").isJsonArray()) {
                for (JsonElement scope : request.getAsJsonArray("scopes")) {
                    if (scope.isJsonPrimitive()) {
                        scopes.add(scope.getAsString());
                    }
                }
            }
        } catch (RuntimeException e) {
            platform.log(Level.WARNING, "Ignored malformed FETCH_SCOPES payload: " + e.getMessage());
            return;
        }

        Map<String, Object> data = platform.events().callFetchScopes(player, requestId, List.copyOf(scopes));
        if (data.isEmpty()) {
            return;
        }
        JsonObject response = new JsonObject();
        response.addProperty("request_id", requestId);
        response.add("data", GSON.toJsonTree(data));
        stream.send(EventType.SCOPE_DATA_RESPONSE, player.getName(), "", response.toString());
    }

    public Platform platform() {
        return platform;
    }

    public XAuthConfig config() {
        return config;
    }

    public Translator translator() {
        return translator;
    }

    public XAuthDaemonClient daemon() {
        return daemon;
    }

    public SessionTokenStore sessionTokens() {
        return sessionTokens;
    }

    public KickTimer kickTimer() {
        return kickTimer;
    }

    public AuthenticationService auth() {
        return auth;
    }

    public AuthenticationFlowManager flow() {
        return flow;
    }

    public FormManager forms() {
        return forms;
    }

    public XAuthCommands commands() {
        return commands;
    }

    public GeoIpFilter geoIp() {
        return geoIp;
    }
}
