package com.chernegasergiy.xauth.common.daemon.protocol;

import com.google.gson.JsonObject;

public record EndSessionResponse(boolean success) {
    public static EndSessionResponse fromJson(JsonObject obj) {
        return new EndSessionResponse(JsonFields.bool(obj, "success"));
    }
}
