package com.liu.workerid.support;

import com.liu.workerid.core.WorkerIdAllocator;

/**
 * Base class with shared helpers (id-space size, first-free computation).
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public abstract class AbstractWorkerIdAllocator implements WorkerIdAllocator {

    /** Inclusive upper bound of the worker id space, derived from {@code workerIdBits}. */
    protected final int maxWorkerId;

    /**
     * @param workerIdBits number of bits reserved for the worker id; must be in {@code (0, 20]}
     * @throws IllegalArgumentException if {@code workerIdBits} is out of range
     * @since 1.0.0
     */
    protected AbstractWorkerIdAllocator(int workerIdBits) {
        if (workerIdBits <= 0 || workerIdBits > 20) {
            throw new IllegalArgumentException("workerIdBits must be in (0, 20]");
        }
        this.maxWorkerId = (1 << workerIdBits) - 1;
    }

    /**
     * Returns the lowest non-negative id in {@code [0, maxWorkerId]} not present in
     * {@code occupied}, or {@code -1} if the space is full.
     *
     * @param occupied the currently used ids
     * @return the lowest free id, or {@code -1}
     * @since 1.0.0
     */
    public int firstFree(long[] occupied) {
        boolean[] used = new boolean[maxWorkerId + 1];
        if (occupied != null) {
            for (long v : occupied) {
                if (v >= 0 && v <= maxWorkerId) {
                    used[(int) v] = true;
                }
            }
        }
        for (int i = 0; i <= maxWorkerId; i++) {
            if (!used[i]) {
                return i;
            }
        }
        return -1;
    }
}
