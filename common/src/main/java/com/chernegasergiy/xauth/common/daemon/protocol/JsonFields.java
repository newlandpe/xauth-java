package com.chernegasergiy.xauth.common.daemon.protocol;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

final class JsonFields {

    private JsonFields() {
    }

    static String string(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return (el != null && !el.isJsonNull()) ? el.getAsString() : "";
    }

    static boolean bool(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return (el != null && !el.isJsonNull()) && el.getAsBoolean();
    }

    static int integer(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return (el != null && !el.isJsonNull()) ? el.getAsInt() : 0;
    }

    static long longValue(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return (el != null && !el.isJsonNull()) ? el.getAsLong() : 0L;
    }
}
