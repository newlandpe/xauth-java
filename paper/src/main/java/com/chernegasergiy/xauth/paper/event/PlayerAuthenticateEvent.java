package com.chernegasergiy.xauth.paper.event;

import com.chernegasergiy.xauth.common.auth.LoginType;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * Fired after the player is authenticated, their session is cached, and their state is restored.
 */
public class PlayerAuthenticateEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final LoginType loginType;

    public PlayerAuthenticateEvent(Player player, LoginType loginType) {
        super(player);
        this.loginType = loginType;
    }

    public LoginType getLoginType() {
        return loginType;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
