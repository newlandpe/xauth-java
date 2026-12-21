package com.chernegasergiy.xauth.common.daemon.protocol;

/**
 * Error codes returned by {@code xauthd} inside {@code AuthStepResponse.error_code}.
 */
public enum AuthErrorCode {
    AUTH_ERROR_NONE(0),
    AUTH_ERROR_INVALID_PASSWORD(1),
    AUTH_ERROR_USER_ALREADY_EXISTS(2),
    AUTH_ERROR_INVALID_TOTP(3),
    AUTH_ERROR_ACCOUNT_LOCKED(4),
    AUTH_ERROR_RATE_LIMITED_IP(5),
    AUTH_ERROR_RATE_LIMITED_USERNAME(6),
    AUTH_ERROR_INVALID_STEP(7);

    private final int code;

    AuthErrorCode(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static AuthErrorCode fromCode(int code) {
        for (AuthErrorCode value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        return AUTH_ERROR_NONE;
    }
}
