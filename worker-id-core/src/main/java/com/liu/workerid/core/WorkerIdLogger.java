package com.liu.workerid.core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tiny logging helper that uses SLF4J when it is on the classpath and degrades to
 * {@code System.err} otherwise. This keeps the core module free of a hard logging
 * dependency while still producing proper, configurable log output inside a normal
 * Spring Boot application (where SLF4J is always present).
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public final class WorkerIdLogger {

    private WorkerIdLogger() {
    }

    /**
     * Returns an SLF4J logger for the given class, or {@code null} if SLF4J is not on the
     * classpath (the caller then degrades to {@link System#err}).
     *
     * @param clazz the class to log for
     * @return a logger, or {@code null} when SLF4J is unavailable
     * @since 1.0.0
     */
    public static Logger of(Class<?> clazz) {
        try {
            return LoggerFactory.getLogger(clazz);
        } catch (Throwable t) {
            // SLF4J not on the classpath: degrade gracefully.
            return null;
        }
    }

    /**
     * Emits a warning. Uses SLF4J when available, otherwise {@code System.err}.
     *
     * @param message the warning message
     * @since 1.0.0
     */
    public static void warn(String message) {
        Logger logger = of(WorkerIdLogger.class);
        if (logger != null) {
            logger.warn(message);
        } else {
            System.err.println("[worker-id] " + message);
        }
    }

    /**
     * Emits a warning with a stack trace. Uses SLF4J when available, otherwise
     * {@code System.err}.
     *
     * @param message the warning message
     * @param t       the exception to log
     * @since 1.0.0
     */
    public static void warn(String message, Throwable t) {
        Logger logger = of(WorkerIdLogger.class);
        if (logger != null) {
            logger.warn(message, t);
        } else {
            System.err.println("[worker-id] " + message + ": " + t.getMessage());
        }
    }
}
