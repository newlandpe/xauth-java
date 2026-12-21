package com.chernegasergiy.xauth.common.platform;

import com.chernegasergiy.xauth.common.auth.ActionType;
import com.chernegasergiy.xauth.common.auth.LoginType;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Fires XAuth lifecycle events as native platform events so other plugins can listen to them.
 */
public interface XAuthEventBus {

    long SCOPE_RESOLVE_TIMEOUT_MS = 2500L;

    /**
     * @return {@code null} when authentication may continue; otherwise the kick message,
     *         which is empty when the cancelling listener gave none.
     */
    String callPreAuthenticate(PlatformPlayer player, LoginType loginType);

    void callAuthenticate(PlatformPlayer player, LoginType loginType);

    void callRegister(PlatformPlayer player);

    void callAuthenticationFailed(PlatformPlayer player, int failedAttempts);

    void callDeauthenticate(PlatformPlayer player, boolean quit);

    /**
     * @return {@code true} when a listener cancelled the event.
     */
    boolean callAuthAction(PlatformPlayer player, ActionType actionType);

    /**
     * Fires {@code FetchScopesEvent} for an online or offline player and resolves
     * both synchronous values and asynchronous scope futures (bounded by 2.5s).
     *
     * @param player {@code null} when the player is offline.
     * @return future completing with the resolved scope values, keyed by scope name.
     */
    CompletableFuture<Map<String, Object>> callFetchScopes(
            String username, PlatformPlayer player, String requestId, List<String> scopes);

    /**
     * Merges synchronous scope values with asynchronous resolver futures, waiting at most
     * {@link #SCOPE_RESOLVE_TIMEOUT_MS} milliseconds per future and ignoring failed/null results.
     */
    static CompletableFuture<Map<String, Object>> resolveScopes(
            Map<String, Object> syncData, Map<String, CompletableFuture<?>> asyncResolvers) {
        if (asyncResolvers.isEmpty()) {
            return CompletableFuture.completedFuture(syncData);
        }

        Map<String, Object> merged = new ConcurrentHashMap<>();
        syncData.forEach((key, value) -> {
            if (value != null) {
                merged.put(key, value);
            }
        });

        CompletableFuture<?>[] tasks = asyncResolvers.entrySet().stream()
                .map(entry -> entry.getValue()
                        .orTimeout(SCOPE_RESOLVE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                        .handle((value, error) -> {
                            if (error == null && value != null) {
                                merged.put(entry.getKey(), value);
                            }
                            return null;
                        }))
                .toArray(CompletableFuture[]::new);

        return CompletableFuture.allOf(tasks).thenApply(ignored -> Map.copyOf(merged));
    }
}
