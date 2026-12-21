package com.chernegasergiy.xauth.nukkit;

import com.chernegasergiy.xauth.common.auth.ActionType;
import com.chernegasergiy.xauth.common.auth.LoginType;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.platform.XAuthEventBus;
import com.chernegasergiy.xauth.nukkit.event.FetchScopesEvent;
import com.chernegasergiy.xauth.nukkit.event.PlayerAuthActionEvent;
import com.chernegasergiy.xauth.nukkit.event.PlayerAuthenticateEvent;
import com.chernegasergiy.xauth.nukkit.event.PlayerAuthenticationFailedEvent;
import com.chernegasergiy.xauth.nukkit.event.PlayerDeauthenticateEvent;
import com.chernegasergiy.xauth.nukkit.event.PlayerPreAuthenticateEvent;
import com.chernegasergiy.xauth.nukkit.event.PlayerRegisterEvent;
import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.event.Event;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Fires the shared XAuth lifecycle as PowerNukkitX events.
 */
final class NukkitEventBus implements XAuthEventBus {

    @Override
    public String callPreAuthenticate(PlatformPlayer player, LoginType loginType) {
        PlayerPreAuthenticateEvent event = call(new PlayerPreAuthenticateEvent(nukkit(player), loginType));
        return event.isCancelled() ? Objects.requireNonNullElse(event.getKickMessage(), "") : null;
    }

    @Override
    public void callAuthenticate(PlatformPlayer player, LoginType loginType) {
        call(new PlayerAuthenticateEvent(nukkit(player), loginType));
    }

    @Override
    public void callRegister(PlatformPlayer player) {
        call(new PlayerRegisterEvent(nukkit(player)));
    }

    @Override
    public void callAuthenticationFailed(PlatformPlayer player, int failedAttempts) {
        call(new PlayerAuthenticationFailedEvent(nukkit(player), failedAttempts));
    }

    @Override
    public void callDeauthenticate(PlatformPlayer player, boolean quit) {
        call(new PlayerDeauthenticateEvent(nukkit(player), quit));
    }

    @Override
    public boolean callAuthAction(PlatformPlayer player, ActionType actionType) {
        return call(new PlayerAuthActionEvent(nukkit(player), actionType)).isCancelled();
    }

    @Override
    public CompletableFuture<Map<String, Object>> callFetchScopes(
            String username, PlatformPlayer player, String requestId, List<String> scopes) {
        FetchScopesEvent event = call(new FetchScopesEvent(
                username, player != null ? nukkit(player) : null, requestId, scopes));
        return XAuthEventBus.resolveScopes(event.getResolvedData(), event.getAsyncResolvers());
    }

    private static Player nukkit(PlatformPlayer player) {
        return (Player) player.handle();
    }

    private static <T extends Event> T call(T event) {
        Server.getInstance().getPluginManager().callEvent(event);
        return event;
    }
}
