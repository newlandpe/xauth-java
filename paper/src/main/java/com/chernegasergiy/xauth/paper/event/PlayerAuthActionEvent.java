package com.chernegasergiy.xauth.paper.event;

import com.chernegasergiy.xauth.common.auth.ActionType;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Fired when an unauthenticated player attempts an action.
 * For {@link ActionType#COMMAND}, it fires for commands outside {@code restrictions.allowed_commands},
 * and cancelling it lets the command run. For other actions, it fires when the matching
 * {@code restrictions.*} option allows the action, and cancelling it blocks the action.
 * Chat actions fire asynchronously. It extends {@link Event} rather than {@code PlayerEvent},
 * because Spigot's {@code PlayerEvent} cannot be asynchronous.
 */
public class PlayerAuthActionEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final ActionType actionType;
    private boolean cancelled;

    public PlayerAuthActionEvent(Player player, ActionType actionType) {
        super(!Bukkit.isPrimaryThread());
        this.player = player;
        this.actionType = actionType;
    }

    public Player getPlayer() {
        return player;
    }

    public ActionType getActionType() {
        return actionType;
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
