package com.chernegasergiy.xauth.common.daemon.protocol;

import com.google.gson.JsonObject;

public record AuthStepResponse(
        boolean success,
        String message,
        String nextAction,
        String sessionToken,
        String flowToken,
        String actionPayload,
        AuthErrorCode errorCode
) {
    public AuthStepResponse {
        message = message == null ? "" : message;
        nextAction = nextAction == null ? "" : nextAction;
        sessionToken = sessionToken == null ? "" : sessionToken;
        flowToken = flowToken == null ? "" : flowToken;
        actionPayload = actionPayload == null ? "" : actionPayload;
        errorCode = errorCode == null ? AuthErrorCode.AUTH_ERROR_NONE : errorCode;
    }

    public static AuthStepResponse fromJson(JsonObject obj) {
        return new AuthStepResponse(
                JsonFields.bool(obj, "success"),
                JsonFields.string(obj, "message"),
                JsonFields.string(obj, "next_action"),
                JsonFields.string(obj, "session_token"),
                JsonFields.string(obj, "flow_token"),
                JsonFields.string(obj, "action_payload"),
                AuthErrorCode.fromCode(JsonFields.integer(obj, "error_code"))
        );
    }
}
