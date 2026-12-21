package com.chernegasergiy.xauth.nukkit;

import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.proxy.WaterdogSupport;
import org.powernukkitx.Player;
import org.powernukkitx.network.process.auth.ClientChainData;

import java.util.Locale;
import java.util.Map;

/**
 * Adapts a PowerNukkitX {@link Player} to the shared core.
 */
public record NukkitPlayer(Player player) implements PlatformPlayer {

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
        return waterdogClaim(WaterdogSupport.CLAIM_IP);
    }

    @Override
    public String getWaterdogXuid() {
        return waterdogClaim(WaterdogSupport.CLAIM_XUID);
    }

    private String waterdogClaim(String key) {
        ClientChainData chainData = player.getClientChainData();
        if (chainData == null) {
            return null;
        }
        Map<String, Object> rawClaims = chainData.getRawClaims();
        if (rawClaims == null) {
            return null;
        }
        Object value = rawClaims.get(key);
        return value == null ? null : value.toString();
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
