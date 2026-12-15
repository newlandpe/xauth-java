package com.chernegasergiy.xauth.common.auth;

/**
 * How a player finished authentication.
 */
public enum LoginType {
    MANUAL("manual"),
    AUTO("auto"),
    REGISTRATION("registration");

    private final String id;

    LoginType(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
