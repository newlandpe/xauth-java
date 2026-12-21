package com.chernegasergiy.xauth.common.daemon.protocol;

/**
 * Command types pushed from {@code xauthd} to the game server over NDJSON-RPC.
 */
public enum CommandType {
    KICK_PLAYER(0),
    SEND_MESSAGE(1),
    FORCE_STATE_SYNC(2),
    REQUIRE_REAUTH(3),
    FETCH_SCOPES(4);

    private final int code;

    CommandType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static CommandType fromCode(int code) {
        for (CommandType value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        return null;
    }
}
