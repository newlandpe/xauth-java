package com.chernegasergiy.xauth.common.exception;

/**
 * The target player has no account on xauthd.
 */
public class NotRegisteredException extends XAuthException {

    public NotRegisteredException(String playerName) {
        super("Player " + playerName + " is not registered.");
    }
}
