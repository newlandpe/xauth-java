package com.chernegasergiy.xauth.common.auth;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.exception.NotRegisteredException;
import com.chernegasergiy.xauth.common.platform.Platform;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.daemon.protocol.PlayerInfoResponse;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Tracks who is authenticated and handles login completion, logout, quit, and admin actions.
 */
public final class AuthenticationService {

    private final XAuthCore core;
    private final Set<String> authenticated = ConcurrentHashMap.newKeySet();

    public AuthenticationService(XAuthCore core) {
        this.core = core;
    }

    public boolean isAuthenticated(String username) {
        return authenticated.contains(key(username));
    }

    public boolean isAuthenticated(PlatformPlayer player) {
        return isAuthenticated(player.getName());
    }

    /**
     * @return lowercase names of authenticated players.
     */
    public Set<String> getAuthenticatedPlayers() {
        return Collections.unmodifiableSet(authenticated);
    }

    public void deauthenticate(PlatformPlayer player) {
        authenticated.remove(key(player.getName()));
    }

    void finalizeAuthentication(PlatformPlayer player, AuthenticationContext context, String sessionToken) {
        Platform platform = core.platform();
        platform.clearTitle(player);
        core.kickTimer().cancel(player);
        authenticated.add(key(player.getName()));
        if (!sessionToken.isEmpty()) {
            core.sessionTokens().set(player.getName(), sessionToken);
        }
        platform.restore(player);
        platform.refreshVisibility(player);
        if (context.getLoginType() == LoginType.REGISTRATION) {
            platform.events().callRegister(player);
        }
        platform.events().callAuthenticate(player, context.getLoginType());
    }

    /**
     * Ends the session on xauthd and protects the player again. Completes on the main thread.
     */
    public CompletableFuture<Void> logout(PlatformPlayer player) {
        String token = core.sessionTokens().get(player.getName());
        core.sessionTokens().remove(player.getName());

        CompletableFuture<?> endSession = CompletableFuture.completedFuture(null);
        if (token != null && !token.isEmpty()) {
            endSession = core.daemon().endSession(player.getName(), token).exceptionally(error -> {
                core.platform().log(Level.WARNING,
                        "Failed to end remote session on xauthd for " + player.getName() + ": " + error.getMessage());
                return null;
            });
        }

        return endSession.thenRunAsync(() -> {
            if (!player.isOnline()) {
                return;
            }
            deauthenticate(player);
            core.kickTimer().cancel(player);
            core.platform().protect(player);
            core.platform().refreshVisibility(player);
            core.platform().events().callDeauthenticate(player, false);
        }, core.platform().mainThread());
    }

    public void handleQuit(PlatformPlayer player) {
        deauthenticate(player);
        core.kickTimer().cancel(player);
        core.platform().clearTitle(player);
        core.platform().restore(player);
        core.platform().events().callDeauthenticate(player, true);
    }

    /**
     * Requires a password change on xauthd. Completes on the main thread, exceptionally with
     * {@link NotRegisteredException} when the player has no account.
     */
    public CompletableFuture<Void> forcePasswordChange(String playerName) {
        return core.daemon().forcePasswordChange(playerName, core.config().forceChangeImmediate())
                .thenAcceptAsync(response -> {
                    if (!response.success()) {
                        throw new NotRegisteredException(playerName);
                    }
                    core.sessionTokens().remove(playerName);
                }, core.platform().mainThread());
    }

    public CompletableFuture<PlayerInfoResponse> lookup(String playerName) {
        return core.daemon().getPlayerInfo(playerName, core.config().serverId() + "-admin");
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
