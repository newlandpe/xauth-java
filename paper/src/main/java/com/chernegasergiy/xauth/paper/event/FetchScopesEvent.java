package com.chernegasergiy.xauth.paper.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fired when xauthd requests custom OAuth2 scopes (such as {@code economy:balance}) for an online player.
 * Listeners fill values with {@link #setScopeValue(String, Object)}; XAuth sends them back to xauthd.
 */
public class FetchScopesEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String requestId;
    private final List<String> requestedScopes;
    private final Map<String, Object> resolvedData = new LinkedHashMap<>();

    public FetchScopesEvent(Player player, String requestId, List<String> requestedScopes) {
        super(player);
        this.requestId = requestId;
        this.requestedScopes = requestedScopes;
    }

    public String getRequestId() {
        return requestId;
    }

    public List<String> getRequestedScopes() {
        return requestedScopes;
    }

    public boolean hasRequestedScope(String scope) {
        return requestedScopes.contains(scope);
    }

    public void setScopeValue(String scope, Object value) {
        resolvedData.put(scope, value);
    }

    public Map<String, Object> getResolvedData() {
        return resolvedData;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
