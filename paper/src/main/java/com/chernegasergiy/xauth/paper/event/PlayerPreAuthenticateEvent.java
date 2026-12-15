package com.chernegasergiy.xauth.paper.event;

import com.chernegasergiy.xauth.common.auth.LoginType;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * Fired after xauthd completes the authentication chain, right before the player is marked authenticated.
 * Cancelling it, or calling {@link #disallow(String)}, restores the player's state and kicks them.
 */
public class PlayerPreAuthenticateEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final LoginType loginType;
    private boolean cancelled;
    private String kickMessage;

    public PlayerPreAuthenticateEvent(Player player, LoginType loginType) {
        super(player);
        this.loginType = loginType;
    }

    public LoginType getLoginType() {
        return loginType;
    }

    public void disallow(String kickMessage) {
        this.kickMessage = kickMessage;
        this.cancelled = true;
    }

    public String getKickMessage() {
        return kickMessage;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
