package com.liu.workerid.support;

import com.liu.workerid.core.AllocateException;
import com.liu.workerid.core.WorkerIdAllocator;

/**
 * Fixed worker id from configuration. Simplest option, useful for static / single-node
 * deployments or when the id is already assigned out-of-band. Always stable.
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public class LocalWorkerIdAllocator extends AbstractWorkerIdAllocator {

    private final long workerId;

    /**
     * @param workerId the fixed worker id (default 10 bits → range {@code [0, 1023]})
     * @throws IllegalArgumentException if {@code workerId} is out of the id space
     * @since 1.0.0
     */
    public LocalWorkerIdAllocator(long workerId) {
        this(workerId, 10);
    }

    /**
     * @param workerId      the fixed worker id
     * @param workerIdBits  number of bits reserved for the worker id; must be in {@code (0, 20]}
     * @throws IllegalArgumentException if {@code workerId} is out of the id space or
     *                                  {@code workerIdBits} is out of range
     * @since 1.0.0
     */
    public LocalWorkerIdAllocator(long workerId, int workerIdBits) {
        super(workerIdBits);
        if (workerId < 0 || workerId > maxWorkerId) {
            throw new IllegalArgumentException("workerId out of range [0, " + maxWorkerId + "]: " + workerId);
        }
        this.workerId = workerId;
    }

    /**
     * @return the configured fixed worker id
     * @since 1.0.0
     */
    @Override
    public long allocate() throws AllocateException {
        return workerId;
    }

    /**
     * @return {@code -1} (the claim never changes)
     * @since 1.0.0
     */
    @Override
    public long renew() throws AllocateException {
        return -1;
    }

    /**
     * No-op: a fixed id needs no release.
     *
     * @since 1.0.0
     */
    @Override
    public void release() {
        // no-op
    }

    /**
     * @return {@code true} — a configured id is by definition stable across restarts
     * @since 1.0.0
     */
    @Override
    public boolean isStable() {
        return true;
    }
}
