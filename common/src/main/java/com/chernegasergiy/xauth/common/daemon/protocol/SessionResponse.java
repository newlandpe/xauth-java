package com.chernegasergiy.xauth.common.daemon.protocol;

import com.google.gson.JsonObject;

public record SessionResponse(
        boolean isValid,
        String username,
        long expiresAt
) {
    public SessionResponse {
        username = username == null ? "" : username;
    }

    public static SessionResponse fromJson(JsonObject obj) {
        return new SessionResponse(
                JsonFields.bool(obj, "is_valid"),
                JsonFields.string(obj, "username"),
                JsonFields.longValue(obj, "expires_at")
        );
    }
}
