package com.liu.workerid.core;

/**
 * Thrown when a worker id cannot be allocated or renewed.
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public class AllocateException extends RuntimeException {

    /**
     * @param message human-readable description of the failure
     * @since 1.0.0
     */
    public AllocateException(String message) {
        super(message);
    }

    /**
     * @param message human-readable description of the failure
     * @param cause   the underlying cause (registry error, etc.)
     * @since 1.0.0
     */
    public AllocateException(String message, Throwable cause) {
        super(message, cause);
    }
}
