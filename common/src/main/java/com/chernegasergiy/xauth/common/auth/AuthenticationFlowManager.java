package com.chernegasergiy.xauth.common.auth;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.exception.AuthStepException;
import com.chernegasergiy.xauth.common.exception.DaemonUnavailableException;
import com.chernegasergiy.xauth.common.exception.XAuthException;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.grpc.AuthStepResponse;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;

/**
 * Drives each player through the {@code register_chain} or {@code login_chain} that xauthd defines,
 * one {@code ProcessAuthStep} call at a time. All state changes happen on the main thread.
 */
public final class AuthenticationFlowManager {

    private static final String ACTION_AUTHENTICATED = "authenticated";
    private static final String ACTION_PREFIX = "require_";

    private final XAuthCore core;
    private final Map<String, AuthenticationStep> steps = new ConcurrentHashMap<>();
    private final Map<String, AuthenticationContext> contexts = new ConcurrentHashMap<>();

    public AuthenticationFlowManager(XAuthCore core) {
        this.core = core;
    }

    public void registerAuthenticationStep(AuthenticationStep step) {
        if (steps.put(step.getId(), step) != null) {
            core.platform().log(Level.WARNING, "Authentication step '" + step.getId() + "' is already registered. Overwriting.");
        }
    }

    public AuthenticationStep getStep(String stepId) {
        return steps.get(stepId);
    }

    public Map<String, AuthenticationStep> getAuthenticationSteps() {
        return Collections.unmodifiableMap(steps);
    }

    public AuthenticationContext getContext(PlatformPlayer player) {
        return contexts.get(key(player));
    }

    public void clearFlow(PlatformPlayer player) {
        contexts.remove(key(player));
    }

    public void startFlow(PlatformPlayer player) {
        contexts.put(key(player), new AuthenticationContext());
        core.platform().protect(player);
        core.platform().refreshVisibility(player);

        String cachedToken = core.config().autoLoginEnabled() ? core.sessionTokens().get(player.getName()) : null;
        if (cachedToken == null || cachedToken.isEmpty()) {
            initFlow(player);
            return;
        }

        core.daemon().validateSession(cachedToken, player.getAddress()).whenCompleteAsync((response, error) -> {
            if (!player.isOnline()) {
                return;
            }
            if (error == null && response.getIsValid()) {
                AuthenticationContext context = getContext(player);
                if (context != null) {
                    context.setLoginType(LoginType.AUTO);
                    player.sendMessage(core.translator().translate(player, "messages.auto_login_success"));
                    finalizeFlow(player, "");
                }
                return;
            }
            if (error != null && XAuthException.unwrap(error) instanceof DaemonUnavailableException unavailable) {
                handleDaemonError(player, unavailable);
                return;
            }
            core.sessionTokens().remove(player.getName());
            initFlow(player);
        }, core.platform().mainThread());
    }

    private void initFlow(PlatformPlayer player) {
        core.daemon().processAuthStep(player.getName(), player.getAddress(), "init", "", "")
                .whenCompleteAsync((result, error) -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    if (error != null) {
                        handleDaemonError(player, XAuthException.unwrap(error));
                        return;
                    }
                    if (!result.getSuccess()) {
                        handleDaemonError(player, new AuthStepException(
                                orDefault(result.getMessage(), "Authentication initialization failed."),
                                0, result.getErrorCode()));
                        return;
                    }
                    handleStepResult(player, result);
                }, core.platform().mainThread());
    }

    /**
     * Sends the player's input for the current step. The future completes on the main thread, exceptionally
     * with {@link AuthStepException} or {@link DaemonUnavailableException} wrapped in a {@link CompletionException}.
     */
    public CompletableFuture<Void> submitStep(PlatformPlayer player, String stepType, String inputData) {
        AuthenticationContext context = getContext(player);
        if (context == null) {
            return CompletableFuture.failedFuture(new AuthStepException("No active authentication flow."));
        }

        return core.daemon()
                .processAuthStep(player.getName(), player.getAddress(), stepType, inputData, context.getFlowToken())
                .handleAsync((result, error) -> {
                    if (error != null) {
                        Throwable cause = XAuthException.unwrap(error);
                        if (cause instanceof AuthStepException) {
                            recordFailure(player, context);
                        }
                        throw new CompletionException(cause);
                    }
                    if (!player.isOnline()) {
                        return null;
                    }
                    if (!result.getFlowToken().isEmpty()) {
                        context.setFlowToken(result.getFlowToken());
                    }
                    if (!result.getSuccess()) {
                        recordFailure(player, context);
                        throw new CompletionException(new AuthStepException(
                                orDefault(result.getMessage(), "Authentication step failed."), 0, result.getErrorCode()));
                    }
                    if ("register".equals(stepType)) {
                        context.setLoginType(LoginType.REGISTRATION);
                    }
                    handleStepResult(player, result);
                    return null;
                }, core.platform().mainThread());
    }

    public void completeStep(PlatformPlayer player, String stepId) {
        finishCustomStep(player, stepId, "completed");
    }

    public void skipStep(PlatformPlayer player, String stepId) {
        finishCustomStep(player, stepId, "skipped");
    }

    private void finishCustomStep(PlatformPlayer player, String stepId, String status) {
        AuthenticationContext context = getContext(player);
        if (context != null) {
            context.setStepStatus(stepId, status);
        }
        submitStep(player, stepId + "_complete", "").whenComplete((ignored, error) -> {
            if (error != null) {
                handleDaemonError(player, XAuthException.unwrap(error));
            }
        });
    }

    private void recordFailure(PlatformPlayer player, AuthenticationContext context) {
        int attempts = context.incrementFailedAttempts();
        core.platform().events().callAuthenticationFailed(player, attempts);
    }

    private void handleStepResult(PlatformPlayer player, AuthStepResponse result) {
        AuthenticationContext context = getContext(player);
        if (context == null) {
            return;
        }
        if (!result.getFlowToken().isEmpty()) {
            context.setFlowToken(result.getFlowToken());
        }
        context.setCurrentAction(result.getNextAction());
        context.setActionMessage(result.getMessage());
        context.setActionPayload(result.getActionPayload());

        if (ACTION_AUTHENTICATED.equals(result.getNextAction())) {
            finalizeFlow(player, result.getSessionToken());
            return;
        }
        dispatchNextAction(player, result.getNextAction(), result.getMessage());
    }

    private void dispatchNextAction(PlatformPlayer player, String nextAction, String message) {
        core.kickTimer().cancel(player);

        switch (nextAction) {
            case "require_password" -> {
                core.kickTimer().schedule(player);
                prompt(player, "messages.login_prompt", "login_prompt", () -> core.forms().sendLoginForm(player));
                return;
            }
            case "require_register" -> {
                core.kickTimer().schedule(player);
                prompt(player, "messages.register_prompt", "register_prompt", () -> core.forms().sendRegisterForm(player));
                return;
            }
            case "require_totp" -> {
                core.kickTimer().schedule(player);
                String setupUri = message.startsWith("otpauth://") ? message : null;
                if (setupUri != null) {
                    player.sendMessage(core.translator().translate(player, "messages.totp_setup_uri", "uri", setupUri));
                }
                prompt(player, "messages.totp_prompt", "totp_prompt", () -> core.forms().sendTotpForm(player, setupUri));
                return;
            }
            default -> {
            }
        }

        if (!nextAction.startsWith(ACTION_PREFIX)) {
            core.platform().log(Level.WARNING,
                    "Unknown next_action '" + nextAction + "' from xauthd for " + player.getName() + ".");
            player.kick(core.translator().translate(player, "messages.unexpected_error"));
            return;
        }

        String stepId = nextAction.substring(ACTION_PREFIX.length());
        AuthenticationStep step = steps.get(stepId);
        if (step != null) {
            core.kickTimer().schedule(player);
            step.start(player);
            return;
        }
        if (core.config().autoCompleteUnhandledSteps()) {
            core.platform().log(Level.FINE, "Auto-completing unhandled xauthd step '" + stepId + "' for " + player.getName() + ".");
            completeStep(player, stepId);
            return;
        }
        core.platform().log(Level.WARNING,
                "xauthd requested step '" + stepId + "' for " + player.getName() + ", but no handler is registered.");
        player.kick(core.translator().translate(player, "messages.custom_step_unavailable", "step", stepId));
    }

    private void prompt(PlatformPlayer player, String messageKey, String titleKey, BooleanSupplier form) {
        player.sendMessage(core.translator().translate(player, messageKey));
        if (!form.getAsBoolean()) {
            core.sendTitle(player, titleKey, Math.max(5, core.config().loginTimeoutSeconds()));
        }
    }

    private void finalizeFlow(PlatformPlayer player, String sessionToken) {
        AuthenticationContext context = getContext(player);
        if (context == null) {
            return;
        }
        LoginType loginType = context.getLoginType();

        String kickMessage = core.platform().events().callPreAuthenticate(player, loginType);
        if (kickMessage != null) {
            core.platform().restore(player);
            player.kick(kickMessage.isEmpty() ? "Authentication cancelled by another plugin." : kickMessage);
            clearFlow(player);
            return;
        }

        core.auth().finalizeAuthentication(player, context, sessionToken);

        switch (loginType) {
            case REGISTRATION -> {
                player.sendMessage(core.translator().translate(player, "messages.register_success"));
                core.sendTitle(player, "register_success", 2);
            }
            case MANUAL -> {
                player.sendMessage(core.translator().translate(player, "messages.login_success"));
                core.sendTitle(player, "login_success", 2);
            }
            case AUTO -> {
            }
        }

        for (AuthenticationStep step : steps.values()) {
            step.onFlowComplete(player, context);
        }
        clearFlow(player);
    }

    public String translateError(PlatformPlayer player, AuthStepException error) {
        String key = switch (error.getErrorCode()) {
            case AUTH_ERROR_INVALID_PASSWORD -> "messages.error_invalid_password";
            case AUTH_ERROR_USER_ALREADY_EXISTS -> "messages.error_user_already_exists";
            case AUTH_ERROR_INVALID_TOTP -> "messages.error_invalid_totp";
            case AUTH_ERROR_ACCOUNT_LOCKED -> "messages.error_account_locked";
            case AUTH_ERROR_RATE_LIMITED_IP -> "messages.error_rate_limited_ip";
            case AUTH_ERROR_RATE_LIMITED_USERNAME -> "messages.error_rate_limited_username";
            case AUTH_ERROR_INVALID_STEP -> "messages.error_invalid_step";
            default -> null;
        };
        if (key != null) {
            return core.translator().translate(player, key);
        }
        return core.translator().translate(player, "messages.auth_step_failed", "reason", error.getMessage());
    }

    private void handleDaemonError(PlatformPlayer player, Throwable error) {
        core.platform().log(Level.SEVERE, "xauthd flow error for " + player.getName() + ": " + error.getMessage());
        if (!player.isOnline()) {
            return;
        }
        if (error instanceof DaemonUnavailableException) {
            player.kick(core.translator().translate(player, "messages.daemon_unavailable"));
        } else if (error instanceof AuthStepException stepError) {
            player.kick(translateError(player, stepError));
        } else {
            player.kick(core.translator().translate(player, "messages.auth_step_failed", "reason", error.getMessage()));
        }
        clearFlow(player);
    }

    private static String orDefault(String value, String fallback) {
        return value.isEmpty() ? fallback : value;
    }

    private static String key(PlatformPlayer player) {
        return player.getName().toLowerCase(Locale.ROOT);
    }
}
