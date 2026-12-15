package com.chernegasergiy.xauth.common.platform;

import com.chernegasergiy.xauth.common.auth.ActionType;
import com.chernegasergiy.xauth.common.auth.LoginType;

import java.util.List;
import java.util.Map;

/**
 * Fires XAuth lifecycle events as native platform events so other plugins can listen to them.
 */
public interface XAuthEventBus {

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
     * @return the scope values resolved by listeners, keyed by scope name.
     */
    Map<String, Object> callFetchScopes(PlatformPlayer player, String requestId, List<String> scopes);
}
