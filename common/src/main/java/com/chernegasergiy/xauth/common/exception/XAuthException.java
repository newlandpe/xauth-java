package com.chernegasergiy.xauth.common.exception;

import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

/**
 * Base class for XAuth failures delivered through {@link java.util.concurrent.CompletableFuture}s.
 */
public class XAuthException extends RuntimeException {

    public XAuthException(String message) {
        super(message);
    }

    public XAuthException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Strips the {@link CompletionException} and {@link ExecutionException} wrappers that futures add.
     */
    public static Throwable unwrap(Throwable error) {
        Throwable current = error;
        while ((current instanceof CompletionException || current instanceof ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }
}
