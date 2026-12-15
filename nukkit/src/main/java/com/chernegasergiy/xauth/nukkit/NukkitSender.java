package com.chernegasergiy.xauth.nukkit;

import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.platform.PlatformSender;
import org.powernukkitx.command.CommandSender;

/**
 * Adapts the console to the shared command handler.
 */
record NukkitSender(CommandSender sender) implements PlatformSender {

    @Override
    public void sendMessage(String message) {
        sender.sendMessage(message);
    }

    @Override
    public boolean hasPermission(String permission) {
        return sender.hasPermission(permission);
    }

    @Override
    public PlatformPlayer asPlayer() {
        return null;
    }
}
