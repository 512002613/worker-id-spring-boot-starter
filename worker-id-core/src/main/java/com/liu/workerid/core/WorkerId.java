package com.liu.workerid.core;

import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Static accessor for the machine / worker number allocated for the current process.
 *
 * <p>This is the primary public API of the starter. Call {@link #current()} (or the
 * {@link #machineId()} alias) from anywhere in your code to obtain the globally unique
 * worker id maintained by the active {@link WorkerIdAllocator}. It is populated
 * automatically by {@link WorkerIdHolder} once the allocation succeeds, so <strong>no
 * dependency injection is required at the call site</strong>. Snowflake / Leaf / any other
 * distributed-id scheme is just a consumer of this number.</p>
 *
 * <pre>{@code
 * int machineNumber = WorkerId.current();
 * }</pre>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public final class WorkerId {

    private static final AtomicReference<State> STATE = new AtomicReference<>();

    private WorkerId() {
    }

    /**
     * Called by {@link WorkerIdHolder} whenever the effective worker id changes.
     *
     * @param instanceId stable identity of the owning process
     * @param workerId   the newly effective worker id
     */
    static void bind(String instanceId, long workerId) {
        STATE.set(new State(instanceId, workerId));
    }

    /** Clears the current binding. Invoked on context shutdown. */
    static void unbind() {
        STATE.set(null);
    }

    /**
     * Returns the current worker id (machine number).
     *
     * @return the current worker id
     * @throws IllegalStateException if no worker id has been allocated yet
     * @since 1.0.0
     */
    public static int current() {
        State s = STATE.get();
        if (s == null) {
            throw new IllegalStateException(
                    "worker id not allocated yet. Make sure a worker-id-* module is on the classpath "
                            + "and worker.id.type is configured, or bind one manually via WorkerId.bind(...).");
        }
        return s.workerId;
    }

    /**
     * Alias of {@link #current()} — the "machine number".
     *
     * @return the current worker id
     * @throws IllegalStateException if no worker id has been allocated yet
     * @since 1.0.0
     */
    public static int machineId() {
        return current();
    }

    /**
     * Returns the stable instance id of the current process, or {@code null} if unbound.
     *
     * @return the instance id, or {@code null}
     * @since 1.0.0
     */
    public static String instanceId() {
        State s = STATE.get();
        return s == null ? null : s.instanceId;
    }

    /**
     * Returns whether a worker id has been allocated.
     *
     * @return {@code true} if a worker id is currently bound
     * @since 1.0.0
     */
    public static boolean allocated() {
        return STATE.get() != null;
    }

    /**
     * Non-throwing variant of {@link #current()}.
     *
     * @return an {@link OptionalInt} containing the worker id, or empty if unbound
     * @since 1.0.0
     */
    public static OptionalInt currentOpt() {
        State s = STATE.get();
        return s == null ? OptionalInt.empty() : OptionalInt.of(s.workerId);
    }

    private static final class State {
        final String instanceId;
        final int workerId;

        State(String instanceId, long workerId) {
            this.instanceId = instanceId;
            this.workerId = (int) workerId;
        }
    }
}
