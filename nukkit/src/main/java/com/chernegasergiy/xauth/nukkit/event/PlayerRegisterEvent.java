package com.chernegasergiy.xauth.nukkit.event;

import org.powernukkitx.Player;
import org.powernukkitx.event.HandlerList;
import org.powernukkitx.event.player.PlayerEvent;

/**
 * Fired when the player completes a registration flow on xauthd, right before {@link PlayerAuthenticateEvent}.
 */
public class PlayerRegisterEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    public PlayerRegisterEvent(Player player) {
        this.player = player;
    }

    public static HandlerList getHandlers() {
        return HANDLERS;
    }
}
