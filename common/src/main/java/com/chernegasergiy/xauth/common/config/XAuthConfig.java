package com.chernegasergiy.xauth.common.config;

import com.chernegasergiy.xauth.common.auth.ActionType;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The platform-independent part of {@code config.yml}.
 */
public record XAuthConfig(
        String rpcAddress,
        String serverId,
        String rpcSecret,
        String tlsCaCert,
        int requestTimeoutSeconds,
        int reconnectIntervalSeconds,
        boolean autoLoginEnabled,
        boolean autoCompleteUnhandledSteps,
        String language,
        boolean titlesEnabled,
        boolean formsEnabled,
        boolean formsKickOnClose,
        boolean formsRulesToggleEnabled,
        boolean forceChangeImmediate,
        boolean logoutCommandAllowed,
        int loginTimeoutSeconds,
        int maxJoinsPerIp,
        boolean geoipEnabled,
        String geoipMode,
        List<String> geoipCountryList,
        Map<String, String> geoipForceResolveHosts,
        String geoipCustomCaBundle,
        Map<ActionType, Boolean> allowedActions,
        List<String> allowedCommands,
        boolean waterdogFixEnabled,
        boolean waterdogForcePlayers,
        String waterdogBindAddress
) {

    public static XAuthConfig load(ConfigSource config) {
        Map<ActionType, Boolean> allowedActions = new EnumMap<>(ActionType.class);
        for (ActionType type : ActionType.values()) {
            if (type.configKey() != null) {
                allowedActions.put(type, config.getBoolean("restrictions." + type.configKey(), type == ActionType.MOVE));
            }
        }
        List<String> allowedCommands = config.getStringList("restrictions.allowed_commands").stream()
                .map(command -> command.toLowerCase(Locale.ROOT))
                .toList();

        return new XAuthConfig(
                config.getString("xauthd.rpc_address", "127.0.0.1:50052"),
                config.getString("xauthd.server_id", "java-1"),
                config.getString("xauthd.rpc_secret", ""),
                config.getString("xauthd.tls_ca_cert", ""),
                config.getInt("xauthd.request_timeout_seconds", 5),
                config.getInt("xauthd.reconnect_interval_seconds", 5),
                config.getBoolean("xauthd.auto_login_enabled", true),
                config.getBoolean("xauthd.auto_complete_unhandled_steps", false),
                config.getString("language", "en_US"),
                config.getBoolean("enable_titles", true),
                config.getBoolean("forms.enabled", false),
                config.getBoolean("forms.kick-on-close", false),
                config.getBoolean("forms.register.rules_toggle.enabled", true),
                config.getBoolean("command_settings.force_change_immediate", true),
                config.getBoolean("command_settings.allow_logout_command", true),
                config.getInt("session.login-timeout", 30),
                config.getInt("ip_limits.max_joins_per_ip", 0),
                config.getBoolean("geoip.enabled", false),
                config.getString("geoip.mode", "blacklist"),
                config.getStringList("geoip.country-list"),
                Map.copyOf(config.getStringMap("geoip.network.force-resolve-hosts")),
                config.getString("geoip.network.custom-ca-bundle", ""),
                Map.copyOf(allowedActions),
                allowedCommands,
                config.getBoolean("waterdog-fix.enabled", false),
                config.getBoolean("waterdog-fix.force-players-to-waterdog", false),
                config.getString("waterdog-fix.waterdog-bind-address", "127.0.0.1")
        );
    }

    public boolean isAllowed(ActionType type) {
        return allowedActions.getOrDefault(type, true);
    }
}
