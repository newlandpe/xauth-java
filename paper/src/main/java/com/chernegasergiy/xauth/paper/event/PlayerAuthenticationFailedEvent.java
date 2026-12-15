package com.chernegasergiy.xauth.paper.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * Fired when the player fails an authentication step, such as a wrong password or TOTP code.
 */
public class PlayerAuthenticationFailedEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int failedAttempts;

    public PlayerAuthenticationFailedEvent(Player player, int failedAttempts) {
        super(player);
        this.failedAttempts = failedAttempts;
    }

    /**
     * @return failed attempts in the player's current authentication flow.
     */
    public int getFailedAttempts() {
        return failedAttempts;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
