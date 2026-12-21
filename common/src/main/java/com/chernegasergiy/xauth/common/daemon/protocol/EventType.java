package com.chernegasergiy.xauth.common.daemon.protocol;

/**
 * Event types sent from the game server to {@code xauthd} over NDJSON-RPC.
 */
public enum EventType {
    SERVER_START(0),
    SERVER_STOP(1),
    PLAYER_JOIN(2),
    PLAYER_QUIT(3),
    STATE_UPDATE(4),
    SCOPE_DATA_RESPONSE(5);

    private final int code;

    EventType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }
}
