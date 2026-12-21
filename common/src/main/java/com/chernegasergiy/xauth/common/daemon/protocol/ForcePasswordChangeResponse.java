package com.chernegasergiy.xauth.common.daemon.protocol;

import com.google.gson.JsonObject;

public record ForcePasswordChangeResponse(boolean success) {
    public static ForcePasswordChangeResponse fromJson(JsonObject obj) {
        return new ForcePasswordChangeResponse(JsonFields.bool(obj, "success"));
    }
}
