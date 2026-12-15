package com.chernegasergiy.xauth.cloudburst.event;

import com.chernegasergiy.xauth.common.auth.ActionType;
import cn.nukkit.Player;
import cn.nukkit.event.Cancellable;
import cn.nukkit.event.HandlerList;
import cn.nukkit.event.player.PlayerEvent;

/**
 * Fired when an unauthenticated player attempts an action.
 * For {@link ActionType#COMMAND}, it fires for commands outside {@code restrictions.allowed_commands},
 * and cancelling it lets the command run. For other actions, it fires when the matching
 * {@code restrictions.*} option allows the action, and cancelling it blocks the action.
 */
public class PlayerAuthActionEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ActionType actionType;

    public PlayerAuthActionEvent(Player player, ActionType actionType) {
        this.player = player;
        this.actionType = actionType;
    }

    public static HandlerList getHandlers() {
        return HANDLERS;
    }

    public ActionType getActionType() {
        return actionType;
    }
}
