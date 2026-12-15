package com.chernegasergiy.xauth.paper.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * Fired when the player logs out, an admin ends their session, or they disconnect.
 */
public class PlayerDeauthenticateEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final boolean quit;

    public PlayerDeauthenticateEvent(Player player, boolean quit) {
        super(player);
        this.quit = quit;
    }

    /**
     * @return {@code true} when the player disconnected, {@code false} when they were logged out while online.
     */
    public boolean isQuit() {
        return quit;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
