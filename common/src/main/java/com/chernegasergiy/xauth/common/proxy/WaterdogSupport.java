package com.chernegasergiy.xauth.common.proxy;

import com.chernegasergiy.xauth.common.config.XAuthConfig;
import com.chernegasergiy.xauth.common.i18n.Translator;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * Validates WaterdogPE proxy connections and resolves real client IP addresses
 * from the {@code Waterdog_IP} and {@code Waterdog_XUID} JWT claims.
 */
public final class WaterdogSupport {

    public static final String CLAIM_IP = "Waterdog_IP";
    public static final String CLAIM_XUID = "Waterdog_XUID";

    private WaterdogSupport() {
    }

    public static boolean matchesBindAddress(String socketAddress, String bindAddress) {
        String normalizedSocket = normalizeAddress(socketAddress);
        String normalizedBind = normalizeAddress(bindAddress);
        return !normalizedSocket.isEmpty() && normalizedSocket.equals(normalizedBind);
    }

    public static String checkLogin(
            XAuthConfig config,
            Translator translator,
            String socketAddress,
            String waterdogIp,
            String waterdogXuid
    ) {
        if (!config.waterdogFixEnabled() || !config.waterdogForcePlayers()) {
            return null;
        }
        boolean hasIp = waterdogIp != null && !waterdogIp.isBlank();
        boolean hasXuid = waterdogXuid != null;
        if (!hasIp || !hasXuid || !matchesBindAddress(socketAddress, config.waterdogBindAddress())) {
            return translator.translateDefault("messages.waterdog_kick_message");
        }
        return null;
    }

    public static String resolveAddress(XAuthConfig config, String socketAddress, String waterdogIp) {
        String fallback = socketAddress == null ? "" : socketAddress;
        if (!config.waterdogFixEnabled()) {
            return fallback;
        }
        if (waterdogIp != null && !waterdogIp.isBlank()
                && matchesBindAddress(socketAddress, config.waterdogBindAddress())) {
            return waterdogIp.trim();
        }
        return fallback;
    }

    private static String normalizeAddress(String address) {
        if (address == null) {
            return "";
        }
        String trimmed = address.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if ("localhost".equals(lower) || "0.0.0.0".equals(lower)) {
            return "127.0.0.1";
        }
        try {
            return InetAddress.getByName(trimmed).getHostAddress();
        } catch (UnknownHostException ignored) {
            return trimmed;
        }
    }
}
