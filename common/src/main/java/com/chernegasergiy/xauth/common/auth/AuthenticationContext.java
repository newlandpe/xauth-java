package com.chernegasergiy.xauth.common.auth;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * State of one player's in-progress xauthd authentication flow.
 */
public final class AuthenticationContext {

    private static final String COMPLETED = "completed";

    private final Map<String, String> stepStatuses = new HashMap<>();
    private LoginType loginType = LoginType.MANUAL;
    private String flowToken = "";
    private String currentAction = "";
    private String actionMessage = "";
    private String actionPayload = "";
    private int failedAttempts;

    public void setStepStatus(String stepId, String status) {
        stepStatuses.put(stepId, status);
    }

    public boolean wasStepCompleted(String stepId) {
        return COMPLETED.equals(stepStatuses.get(stepId));
    }

    public List<String> getCompletedSteps() {
        return stepStatuses.entrySet().stream()
                .filter(entry -> COMPLETED.equals(entry.getValue()))
                .map(Map.Entry::getKey)
                .toList();
    }

    public LoginType getLoginType() {
        return loginType;
    }

    public void setLoginType(LoginType loginType) {
        this.loginType = loginType;
    }

    public String getFlowToken() {
        return flowToken;
    }

    public void setFlowToken(String flowToken) {
        this.flowToken = flowToken;
    }

    public String getCurrentAction() {
        return currentAction;
    }

    public void setCurrentAction(String currentAction) {
        this.currentAction = currentAction;
    }

    public String getActionMessage() {
        return actionMessage;
    }

    public void setActionMessage(String actionMessage) {
        this.actionMessage = actionMessage;
    }

    public String getActionPayload() {
        return actionPayload;
    }

    public void setActionPayload(String actionPayload) {
        this.actionPayload = actionPayload;
    }

    public int incrementFailedAttempts() {
        return ++failedAttempts;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }
}
