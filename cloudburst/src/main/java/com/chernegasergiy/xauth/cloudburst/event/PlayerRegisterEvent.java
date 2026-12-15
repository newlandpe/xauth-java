package com.chernegasergiy.xauth.cloudburst.event;

import cn.nukkit.Player;
import cn.nukkit.event.HandlerList;
import cn.nukkit.event.player.PlayerEvent;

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
