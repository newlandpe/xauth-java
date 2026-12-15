package com.chernegasergiy.xauth.nukkit.event;

import org.powernukkitx.Player;
import org.powernukkitx.event.HandlerList;
import org.powernukkitx.event.player.PlayerEvent;

/**
 * Fired when the player logs out, an admin ends their session, or they disconnect.
 */
public class PlayerDeauthenticateEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final boolean quit;

    public PlayerDeauthenticateEvent(Player player, boolean quit) {
        this.player = player;
        this.quit = quit;
    }

    public static HandlerList getHandlers() {
        return HANDLERS;
    }

    /**
     * @return {@code true} when the player disconnected, {@code false} when they were logged out while online.
     */
    public boolean isQuit() {
        return quit;
    }
}
