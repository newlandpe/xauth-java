package com.chernegasergiy.xauth.common.exception;

import com.chernegasergiy.xauth.common.daemon.protocol.AuthErrorCode;

/**
 * xauthd rejected an authentication step or the RPC call failed with a non-retryable status.
 */
public class AuthStepException extends XAuthException {

    private static final int STATUS_PERMISSION_DENIED = 7;
    private static final int STATUS_RESOURCE_EXHAUSTED = 8;

    private final int statusCode;
    private final AuthErrorCode errorCode;

    public AuthStepException(String message) {
        this(message, 0, AuthErrorCode.AUTH_ERROR_NONE);
    }

    public AuthStepException(String message, int statusCode, AuthErrorCode errorCode) {
        super(message);
        this.statusCode = statusCode;
        this.errorCode = errorCode;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public AuthErrorCode getErrorCode() {
        return errorCode;
    }

    /**
     * @return {@code true} when retrying cannot help and the player should be kicked.
     */
    public boolean isFatal() {
        return switch (errorCode) {
            case AUTH_ERROR_ACCOUNT_LOCKED, AUTH_ERROR_RATE_LIMITED_IP, AUTH_ERROR_RATE_LIMITED_USERNAME -> true;
            default -> statusCode == STATUS_PERMISSION_DENIED || statusCode == STATUS_RESOURCE_EXHAUSTED;
        };
    }
}
