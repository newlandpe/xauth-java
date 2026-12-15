package com.chernegasergiy.xauth.common.exception;

/**
 * xauthd did not answer: the gRPC call ended with {@code UNAVAILABLE} or {@code DEADLINE_EXCEEDED}.
 */
public class DaemonUnavailableException extends XAuthException {

    public DaemonUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
