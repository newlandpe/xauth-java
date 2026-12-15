package com.chernegasergiy.xauth.common.auth;

import com.chernegasergiy.xauth.common.platform.PlatformPlayer;

/**
 * A custom in-game step from an xauthd chain, such as {@code captcha}. When xauthd answers
 * {@code next_action = "require_<id>"}, XAuth calls {@link #start(PlatformPlayer)} on the step with that id.
 * The step then calls {@link AuthenticationFlowManager#completeStep} or {@link AuthenticationFlowManager#skipStep}.
 */
public interface AuthenticationStep {

    String getId();

    void start(PlatformPlayer player);

    /**
     * Called for every registered step after the player finishes the whole flow.
     */
    default void onFlowComplete(PlatformPlayer player, AuthenticationContext context) {
    }
}
