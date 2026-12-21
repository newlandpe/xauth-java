package com.chernegasergiy.xauth.paper;

import com.chernegasergiy.xauth.common.auth.ActionType;
import com.chernegasergiy.xauth.common.auth.LoginType;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.platform.XAuthEventBus;
import com.chernegasergiy.xauth.paper.event.FetchScopesEvent;
import com.chernegasergiy.xauth.paper.event.PlayerAuthActionEvent;
import com.chernegasergiy.xauth.paper.event.PlayerAuthenticateEvent;
import com.chernegasergiy.xauth.paper.event.PlayerAuthenticationFailedEvent;
import com.chernegasergiy.xauth.paper.event.PlayerDeauthenticateEvent;
import com.chernegasergiy.xauth.paper.event.PlayerPreAuthenticateEvent;
import com.chernegasergiy.xauth.paper.event.PlayerRegisterEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Fires the shared XAuth lifecycle as Bukkit events.
 */
final class PaperEventBus implements XAuthEventBus {

    @Override
    public String callPreAuthenticate(PlatformPlayer player, LoginType loginType) {
        PlayerPreAuthenticateEvent event = call(new PlayerPreAuthenticateEvent(bukkit(player), loginType));
        return event.isCancelled() ? Objects.requireNonNullElse(event.getKickMessage(), "") : null;
    }

    @Override
    public void callAuthenticate(PlatformPlayer player, LoginType loginType) {
        call(new PlayerAuthenticateEvent(bukkit(player), loginType));
    }

    @Override
    public void callRegister(PlatformPlayer player) {
        call(new PlayerRegisterEvent(bukkit(player)));
    }

    @Override
    public void callAuthenticationFailed(PlatformPlayer player, int failedAttempts) {
        call(new PlayerAuthenticationFailedEvent(bukkit(player), failedAttempts));
    }

    @Override
    public void callDeauthenticate(PlatformPlayer player, boolean quit) {
        call(new PlayerDeauthenticateEvent(bukkit(player), quit));
    }

    @Override
    public boolean callAuthAction(PlatformPlayer player, ActionType actionType) {
        return call(new PlayerAuthActionEvent(bukkit(player), actionType)).isCancelled();
    }

    @Override
    public CompletableFuture<Map<String, Object>> callFetchScopes(
            String username, PlatformPlayer player, String requestId, List<String> scopes) {
        FetchScopesEvent event = call(new FetchScopesEvent(
                username, player != null ? bukkit(player) : null, requestId, scopes));
        return XAuthEventBus.resolveScopes(event.getResolvedData(), event.getAsyncResolvers());
    }

    private static Player bukkit(PlatformPlayer player) {
        return (Player) player.handle();
    }

    private static <T extends Event> T call(T event) {
        Bukkit.getPluginManager().callEvent(event);
        return event;
    }
}
