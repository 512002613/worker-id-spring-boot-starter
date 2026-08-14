package com.liu.workerid.core;

/**
 * Allocates and maintains a unique worker id (the "machine number") for the current
 * process. Implementations must guarantee uniqueness among <em>live</em> instances within
 * the configured id space (default {@code 0..1023}).
 *
 * <p>The lifecycle is: {@link #allocate()} once at bootstrap, periodic {@link #renew()}
 * via the background scheduler, and {@link #release()} on graceful shutdown.</p>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public interface WorkerIdAllocator {

    /**
     * Claim a worker id for this instance. Called once during bootstrap.
     *
     * @return the claimed worker id
     * @throws AllocateException if no id could be claimed
     * @since 1.0.0
     */
    long allocate() throws AllocateException;

    /**
     * Refresh / keep-alive the claim. Called periodically by the renewal scheduler.
     * Implementations that lost their claim (e.g. session expired) should reclaim and
     * may return a <em>different</em> worker id. Returning a negative value signals
     * "claim is healthy and unchanged".
     *
     * @return the current worker id (may differ from the originally allocated one) or a
     *         negative value when the claim is unchanged and healthy
     * @throws AllocateException if re-claim failed
     * @since 1.0.0
     */
    long renew() throws AllocateException;

    /**
     * Release the claim (graceful shutdown).
     *
     * @since 1.0.0
     */
    void release();

    /**
     * Whether the same instance is expected to reclaim the same worker id across restarts.
     * Backends that key their claim on the stable {@code instanceId} (Consul / Redis /
     * Nacos) return {@code true}; ephemeral backends (Zookeeper / Etcd) return
     * {@code false}.
     *
     * @return {@code true} if the worker id is stable across restarts
     * @since 1.0.0
     */
    default boolean isStable() {
        return false;
    }
}
