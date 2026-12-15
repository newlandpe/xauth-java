package com.chernegasergiy.xauth.cloudburst.event;

import cn.nukkit.Player;
import cn.nukkit.event.HandlerList;
import cn.nukkit.event.player.PlayerEvent;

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
