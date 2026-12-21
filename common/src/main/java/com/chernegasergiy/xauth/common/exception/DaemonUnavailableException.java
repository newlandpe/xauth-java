package com.chernegasergiy.xauth.common.exception;

/**
 * xauthd did not answer: the connection is unavailable or the request timed out.
 */
public class DaemonUnavailableException extends XAuthException {

    public DaemonUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
