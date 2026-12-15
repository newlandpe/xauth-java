package com.chernegasergiy.xauth.common.exception;

import com.chernegasergiy.xauth.grpc.AuthErrorCode;

/**
 * xauthd rejected an authentication step or the gRPC call failed with a non-retryable status.
 */
public class AuthStepException extends XAuthException {

    private static final int STATUS_PERMISSION_DENIED = 7;
    private static final int STATUS_RESOURCE_EXHAUSTED = 8;

    private final int grpcStatusCode;
    private final AuthErrorCode errorCode;

    public AuthStepException(String message) {
        this(message, 0, AuthErrorCode.AUTH_ERROR_NONE);
    }

    public AuthStepException(String message, int grpcStatusCode, AuthErrorCode errorCode) {
        super(message);
        this.grpcStatusCode = grpcStatusCode;
        this.errorCode = errorCode;
    }

    public int getGrpcStatusCode() {
        return grpcStatusCode;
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
            default -> grpcStatusCode == STATUS_PERMISSION_DENIED || grpcStatusCode == STATUS_RESOURCE_EXHAUSTED;
        };
    }
}
