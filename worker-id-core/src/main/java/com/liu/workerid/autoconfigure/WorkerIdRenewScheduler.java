package com.liu.workerid.autoconfigure;

import com.liu.workerid.core.AllocateException;
import com.liu.workerid.core.WorkerIdAllocator;
import com.liu.workerid.core.WorkerIdHolder;
import com.liu.workerid.core.WorkerIdLogger;
import org.springframework.context.SmartLifecycle;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Background scheduler that keeps the worker id claim alive ("维护更新"). It periodically
 * calls {@link WorkerIdAllocator#renew()}; if the allocator returns a new worker id (e.g. a
 * reclaimed slot after a session/lease loss), the holder is updated and a
 * {@link com.liu.workerid.core.WorkerIdChangedEvent} is published.
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public class WorkerIdRenewScheduler implements SmartLifecycle {

    private final WorkerIdHolder holder;
    private final WorkerIdAllocator allocator;
    private final WorkerIdProperties properties;
    private final ScheduledExecutorService scheduler;
    private final AtomicBoolean running = new AtomicBoolean(false);

    /**
     * @param holder     the worker-id holder to update on reclaim
     * @param allocator  the active allocator
     * @param properties the worker-id configuration (for the interval)
     * @since 1.0.0
     */
    public WorkerIdRenewScheduler(WorkerIdHolder holder, WorkerIdAllocator allocator,
                                  WorkerIdProperties properties) {
        this.holder = holder;
        this.allocator = allocator;
        this.properties = properties;
        ThreadFactory tf = r -> {
            Thread t = new Thread(r, "worker-id-renew");
            t.setDaemon(true);
            return t;
        };
        this.scheduler = Executors.newSingleThreadScheduledExecutor(tf);
    }

    /**
     * Starts the fixed-delay renewal loop with the configured interval (clamped to a
     * minimum of 1 second).
     *
     * @since 1.0.0
     */
    @Override
    public void start() {
        if (running.compareAndSet(false, true)) {
            long interval = Math.max(1000L, properties.getRenewIntervalMs());
            scheduler.scheduleWithFixedDelay(this::tick, interval, interval, TimeUnit.MILLISECONDS);
        }
    }

    /**
     * One renewal / allocation attempt. If the holder is not yet allocated, it (re)allocates;
     * otherwise it renews. A returned id {@code >= 0} updates the holder. Any failure is
     * swallowed so the scheduler thread never dies.
     *
     * @since 1.0.0
     */
    private void tick() {
        try {
            long id;
            if (!holder.isAllocated()) {
                // Fail-soft bootstrap: keep retrying allocation in the background until the
                // registry becomes reachable. WorkerId.current() throws in the meantime.
                id = allocator.allocate();
            } else {
                id = allocator.renew();
            }
            if (id >= 0) {
                holder.setWorkerId(id);
            }
        } catch (Throwable t) {
            // never let a failure kill the scheduler
            WorkerIdLogger.warn("worker id allocate/renew failed: " + t.getMessage());
        }
    }

    /**
     * Stops the scheduler, cancelling the executor.
     *
     * @since 1.0.0
     */
    @Override
    public void stop() {
        if (running.compareAndSet(true, false)) {
            scheduler.shutdownNow();
        }
    }

    /**
     * @return whether the scheduler is currently running
     * @since 1.0.0
     */
    @Override
    public boolean isRunning() {
        return running.get();
    }

    /**
     * Runs at the latest phase so it stops before the beans it depends on.
     *
     * @return {@link Integer#MAX_VALUE}
     * @since 1.0.0
     */
    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }
}
