package com.chernegasergiy.xauth.cloudburst.event;

import cn.nukkit.Player;
import cn.nukkit.event.HandlerList;
import cn.nukkit.event.player.PlayerEvent;

/**
 * Fired when the player fails an authentication step, such as a wrong password or TOTP code.
 */
public class PlayerAuthenticationFailedEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int failedAttempts;

    public PlayerAuthenticationFailedEvent(Player player, int failedAttempts) {
        this.player = player;
        this.failedAttempts = failedAttempts;
    }

    public static HandlerList getHandlers() {
        return HANDLERS;
    }

    /**
     * @return failed attempts in the player's current authentication flow.
     */
    public int getFailedAttempts() {
        return failedAttempts;
    }
}
