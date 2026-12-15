package com.chernegasergiy.xauth.nukkit.event;

import com.chernegasergiy.xauth.common.auth.LoginType;
import org.powernukkitx.Player;
import org.powernukkitx.event.Cancellable;
import org.powernukkitx.event.HandlerList;
import org.powernukkitx.event.player.PlayerEvent;

/**
 * Fired after xauthd completes the authentication chain, right before the player is marked authenticated.
 * Cancelling it, or calling {@link #disallow(String)}, restores the player's state and kicks them.
 */
public class PlayerPreAuthenticateEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final LoginType loginType;
    private String kickMessage;

    public PlayerPreAuthenticateEvent(Player player, LoginType loginType) {
        this.player = player;
        this.loginType = loginType;
    }

    public static HandlerList getHandlers() {
        return HANDLERS;
    }

    public LoginType getLoginType() {
        return loginType;
    }

    public void disallow(String kickMessage) {
        this.kickMessage = kickMessage;
        setCancelled(true);
    }

    public String getKickMessage() {
        return kickMessage;
    }
}
