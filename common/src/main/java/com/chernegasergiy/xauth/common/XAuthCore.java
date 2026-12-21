package com.chernegasergiy.xauth.common;

import com.chernegasergiy.xauth.common.api.XAuthAPI;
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
import com.chernegasergiy.xauth.common.proxy.WaterdogSupport;
import com.chernegasergiy.xauth.common.session.SessionTokenStore;
import com.chernegasergiy.xauth.common.daemon.protocol.CommandType;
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
    private final XAuthAPI api;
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
        this.api = new XAuthAPI(this.auth, this.flow);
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
     * Reloads {@code config.yml}. The xauthd address, server ID, RPC secret, and TLS settings apply after a restart.
     */
    public void reload() {
        config = XAuthConfig.load(platform.reloadConfig());
        translator = new Translator(config.language());
        for (PlatformPlayer player : platform.getOnlinePlayers()) {
            platform.refreshVisibility(player);
        }
    }

    public String resolveAddress(PlatformPlayer player) {
        return WaterdogSupport.resolveAddress(config, player.getAddress(), player.getWaterdogIp());
    }

    public String checkWaterdogLogin(String socketAddress, String waterdogIp, String waterdogXuid) {
        return WaterdogSupport.checkLogin(config, translator, socketAddress, waterdogIp, waterdogXuid);
    }

    public boolean isIpLimitExceeded(String ipAddress) {
        int limit = config.maxJoinsPerIp();
        if (limit <= 0) {
            return false;
        }
        long connections = platform.getOnlinePlayers().stream()
                .filter(player -> resolveAddress(player).equals(ipAddress))
                .count();
        return connections >= limit;
    }

    public void handleJoin(PlatformPlayer player) {
        stream.send(EventType.PLAYER_JOIN, player.getName(), resolveAddress(player), "");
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
        PlatformPlayer onlinePlayer = (player != null && player.isOnline()) ? player : null;
        String payload = command.payload();

        if (command.type() == CommandType.FETCH_SCOPES) {
            handleFetchScopes(command.targetUsername(), onlinePlayer, payload);
            return;
        }

        if (onlinePlayer == null) {
            return;
        }
        switch (command.type()) {
            case KICK_PLAYER -> onlinePlayer.kick(payload.isEmpty() ? "Disconnected by xauthd." : payload);
            case SEND_MESSAGE -> {
                if (!payload.isEmpty()) {
                    onlinePlayer.sendMessage(payload);
                }
            }
            case REQUIRE_REAUTH -> {
                auth.deauthenticate(onlinePlayer);
                sessionTokens.remove(onlinePlayer.getName());
                if (!payload.isEmpty()) {
                    onlinePlayer.sendMessage("§e" + payload);
                }
                flow.startFlow(onlinePlayer);
            }
            case FORCE_STATE_SYNC -> platform.log(Level.FINE, "Received FORCE_STATE_SYNC for " + onlinePlayer.getName() + ".");
            default -> {
            }
        }
    }

    private void handleFetchScopes(String username, PlatformPlayer player, String payload) {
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

        platform.events().callFetchScopes(username, player, requestId, List.copyOf(scopes))
                .thenAccept(data -> {
                    JsonObject response = new JsonObject();
                    response.addProperty("request_id", requestId);
                    response.add("data", GSON.toJsonTree(data != null ? data : Map.of()));
                    stream.send(EventType.SCOPE_DATA_RESPONSE, username, "", response.toString());
                });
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

    public XAuthAPI api() {
        return api;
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
