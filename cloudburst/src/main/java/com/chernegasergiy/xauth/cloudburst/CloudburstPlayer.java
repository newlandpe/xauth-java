package com.chernegasergiy.xauth.cloudburst;

import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.proxy.WaterdogSupport;
import cn.nukkit.Player;
import cn.nukkit.utils.LoginChainData;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Locale;

/**
 * Adapts a Cloudburst Nukkit {@link Player} to the shared core.
 */
public record CloudburstPlayer(Player player) implements PlatformPlayer {

    @Override
    public String getName() {
        return player.getName();
    }

    @Override
    public String getAddress() {
        String address = player.getAddress();
        return address == null ? "" : address;
    }

    @Override
    public String getWaterdogIp() {
        return waterdogClaim(player.getLoginChainData(), WaterdogSupport.CLAIM_IP);
    }

    @Override
    public String getWaterdogXuid() {
        return waterdogClaim(player.getLoginChainData(), WaterdogSupport.CLAIM_XUID);
    }

    /**
     * Reads a WaterdogPE JWT claim via reflection because ShadowJar relocates
     * {@code com.google.gson} while Nukkit returns an unrelocated {@code JsonObject}.
     */
    public static String waterdogClaim(LoginChainData chainData, String key) {
        if (chainData == null) {
            return null;
        }
        try {
            Object raw = chainData.getClass().getMethod("getRawData").invoke(chainData);
            if (raw == null) {
                return null;
            }
            JsonElement parsed = JsonParser.parseString(raw.toString());
            if (!parsed.isJsonObject()) {
                return null;
            }
            JsonObject obj = parsed.getAsJsonObject();
            JsonElement value = obj.get(key);
            return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    @Override
    public boolean isOnline() {
        return player.isOnline();
    }

    @Override
    public void sendMessage(String message) {
        player.sendMessage(message);
    }

    @Override
    public void kick(String reason) {
        player.kick(reason);
    }

    @Override
    public boolean hasPermission(String permission) {
        return player.hasPermission(permission);
    }

    @Override
    public String getLocale() {
        Locale locale = player.getLocale();
        return locale == null ? null : locale.toString();
    }

    @Override
    public Object handle() {
        return player;
    }
}
