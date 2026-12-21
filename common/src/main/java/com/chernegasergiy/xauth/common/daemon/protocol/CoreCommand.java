package com.chernegasergiy.xauth.common.daemon.protocol;

import com.google.gson.JsonObject;

public record CoreCommand(
        CommandType type,
        String targetUsername,
        String payload
) {
    public CoreCommand {
        targetUsername = targetUsername == null ? "" : targetUsername;
        payload = payload == null ? "" : payload;
    }

    public static CoreCommand fromJson(JsonObject obj) {
        CommandType type = CommandType.fromCode(JsonFields.integer(obj, "type"));
        if (type == null) {
            return null;
        }
        return new CoreCommand(
                type,
                JsonFields.string(obj, "target_username"),
                JsonFields.string(obj, "payload")
        );
    }
}
