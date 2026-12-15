package com.chernegasergiy.xauth.paper;

import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import org.bukkit.entity.Player;

import java.net.InetSocketAddress;

/**
 * Adapts a Bukkit {@link Player} to the shared core. Uses only Bukkit API so it also runs on Spigot.
 */
@SuppressWarnings("deprecation")
public record PaperPlayer(Player player) implements PlatformPlayer {

    @Override
    public String getName() {
        return player.getName();
    }

    @Override
    public String getAddress() {
        InetSocketAddress address = player.getAddress();
        return address == null || address.getAddress() == null ? "" : address.getAddress().getHostAddress();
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
        player.kickPlayer(reason);
    }

    @Override
    public boolean hasPermission(String permission) {
        return player.hasPermission(permission);
    }

    @Override
    public String getLocale() {
        return player.getLocale();
    }

    @Override
    public Object handle() {
        return player;
    }
}
