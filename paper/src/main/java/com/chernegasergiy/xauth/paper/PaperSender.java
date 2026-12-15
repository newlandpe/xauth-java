package com.chernegasergiy.xauth.paper;

import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.platform.PlatformSender;
import org.bukkit.command.CommandSender;

/**
 * Adapts the console or a command block to the shared command handler.
 */
record PaperSender(CommandSender sender) implements PlatformSender {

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
