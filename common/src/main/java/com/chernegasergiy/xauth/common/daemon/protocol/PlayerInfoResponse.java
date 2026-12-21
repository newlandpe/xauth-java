package com.chernegasergiy.xauth.common.daemon.protocol;

import com.google.gson.JsonObject;

public record PlayerInfoResponse(
        boolean exists,
        String username,
        boolean isBanned,
        boolean has2Fa,
        String lastIp,
        long lastLogin,
        int failedAttempts
) {
    public PlayerInfoResponse {
        username = username == null ? "" : username;
        lastIp = lastIp == null ? "" : lastIp;
    }

    public static PlayerInfoResponse fromJson(JsonObject obj) {
        return new PlayerInfoResponse(
                JsonFields.bool(obj, "exists"),
                JsonFields.string(obj, "username"),
                JsonFields.bool(obj, "is_banned"),
                JsonFields.bool(obj, "has_2fa"),
                JsonFields.string(obj, "last_ip"),
                JsonFields.longValue(obj, "last_login"),
                JsonFields.integer(obj, "failed_attempts")
        );
    }
}
