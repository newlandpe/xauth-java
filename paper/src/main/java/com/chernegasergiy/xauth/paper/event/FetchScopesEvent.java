package com.chernegasergiy.xauth.paper.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Fired when xauthd requests custom OAuth2 scopes (such as {@code economy:balance}) for an online or offline player.
 * Listeners fill values synchronously with {@link #setScopeValue(String, Object)} or asynchronously with
 * {@link #setScopeValueAsync(String, CompletableFuture)}.
 */
public class FetchScopesEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String username;
    private final Player player;
    private final String requestId;
    private final List<String> requestedScopes;
    private final Map<String, Object> resolvedData = new LinkedHashMap<>();
    private final Map<String, CompletableFuture<?>> asyncResolvers = new LinkedHashMap<>();

    public FetchScopesEvent(String username, Player player, String requestId, List<String> requestedScopes) {
        this.username = username;
        this.player = player;
        this.requestId = requestId;
        this.requestedScopes = requestedScopes;
    }

    public String getUsername() {
        return username;
    }

    /**
     * @return the online player, or {@code null} if the player is offline.
     */
    public Player getPlayer() {
        return player;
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

    public void setScopeValueAsync(String scope, CompletableFuture<?> future) {
        asyncResolvers.put(scope, future);
    }

    public Map<String, Object> getResolvedData() {
        return resolvedData;
    }

    public Map<String, CompletableFuture<?>> getAsyncResolvers() {
        return asyncResolvers;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
