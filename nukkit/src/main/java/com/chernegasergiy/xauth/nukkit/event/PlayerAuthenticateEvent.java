package com.chernegasergiy.xauth.nukkit.event;

import com.chernegasergiy.xauth.common.auth.LoginType;
import org.powernukkitx.Player;
import org.powernukkitx.event.HandlerList;
import org.powernukkitx.event.player.PlayerEvent;

/**
 * Fired after the player is authenticated, their session is cached, and their state is restored.
 */
public class PlayerAuthenticateEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final LoginType loginType;

    public PlayerAuthenticateEvent(Player player, LoginType loginType) {
        this.player = player;
        this.loginType = loginType;
    }

    public static HandlerList getHandlers() {
        return HANDLERS;
    }

    public LoginType getLoginType() {
        return loginType;
    }
}
