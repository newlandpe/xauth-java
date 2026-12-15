package com.chernegasergiy.xauth.paper.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * Fired when the player completes a registration flow on xauthd, right before {@link PlayerAuthenticateEvent}.
 */
public class PlayerRegisterEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    public PlayerRegisterEvent(Player player) {
        super(player);
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
