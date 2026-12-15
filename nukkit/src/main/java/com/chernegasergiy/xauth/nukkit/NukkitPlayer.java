package com.chernegasergiy.xauth.nukkit;

import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import org.powernukkitx.Player;

import java.util.Locale;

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
