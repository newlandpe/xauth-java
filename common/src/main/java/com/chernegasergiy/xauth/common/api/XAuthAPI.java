package com.chernegasergiy.xauth.common.api;

import com.chernegasergiy.xauth.common.auth.AuthenticationFlowManager;
import com.chernegasergiy.xauth.common.auth.AuthenticationService;
import com.chernegasergiy.xauth.common.auth.AuthenticationStep;
import com.chernegasergiy.xauth.common.daemon.protocol.PlayerInfoResponse;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Public facade for external plugins integrating with XAuth.
 */
public final class XAuthAPI {

    private final AuthenticationService auth;
    private final AuthenticationFlowManager flow;

    public XAuthAPI(AuthenticationService auth, AuthenticationFlowManager flow) {
        this.auth = auth;
        this.flow = flow;
    }

    public boolean isAuthenticated(String username) {
        return auth.isAuthenticated(username);
    }

    public boolean isAuthenticated(PlatformPlayer player) {
        return auth.isAuthenticated(player);
    }

    /**
     * @return lowercase names of currently authenticated players.
     */
    public Set<String> getAuthenticatedPlayers() {
        return auth.getAuthenticatedPlayers();
    }

    public CompletableFuture<PlayerInfoResponse> lookup(String username) {
        return auth.lookup(username);
    }

    public void registerAuthenticationStep(AuthenticationStep step) {
        flow.registerAuthenticationStep(step);
    }

    public void completeAuthenticationStep(PlatformPlayer player, String stepId) {
        flow.completeStep(player, stepId);
    }

    public void skipAuthenticationStep(PlatformPlayer player, String stepId) {
        flow.skipStep(player, stepId);
    }
}
