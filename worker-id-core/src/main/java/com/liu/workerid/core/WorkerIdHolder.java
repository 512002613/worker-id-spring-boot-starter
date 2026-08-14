package com.liu.workerid.core;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.ApplicationEventPublisherAware;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Holds the effective worker id for the current process and notifies listeners on change.
 * Also keeps the static {@link WorkerId} facade in sync so callers can read it without DI.
 *
 * <p>Implements {@link ApplicationEventPublisherAware} so that a {@link WorkerIdChangedEvent}
 * is published through the Spring {@code ApplicationEventPublisher} (making it consumable via
 * {@code @EventListener}) in addition to any {@link WorkerIdChangeListener} beans that are
 * auto-collected by the core auto-configuration.</p>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public class WorkerIdHolder implements ApplicationEventPublisherAware {

    private volatile long workerId = -1L;
    private final String instanceId;
    private final List<WorkerIdChangeListener> listeners = new CopyOnWriteArrayList<>();
    private ApplicationEventPublisher eventPublisher;

    /**
     * @param instanceId the stable identity of this process
     * @since 1.0.0
     */
    public WorkerIdHolder(String instanceId) {
        this.instanceId = instanceId;
    }

    /**
     * Captures the Spring event publisher so change events can be broadcast.
     *
     * @param applicationEventPublisher the publisher injected by Spring
     * @since 1.0.0
     */
    @Override
    public void setApplicationEventPublisher(ApplicationEventPublisher applicationEventPublisher) {
        this.eventPublisher = applicationEventPublisher;
    }

    /**
     * @return the stable identity of this process
     * @since 1.0.0
     */
    public String getInstanceId() {
        return instanceId;
    }

    /**
     * @return {@code true} once a worker id has been successfully allocated
     * @since 1.0.0
     */
    public boolean isAllocated() {
        return workerId >= 0;
    }

    /**
     * @return the current worker id
     * @throws IllegalStateException if no worker id has been allocated yet
     * @since 1.0.0
     */
    public long getWorkerId() {
        if (workerId < 0) {
            throw new IllegalStateException("worker id has not been allocated yet");
        }
        return workerId;
    }

    /**
     * Records the effective worker id, keeps the static {@link WorkerId} facade in sync,
     * publishes a {@link WorkerIdChangedEvent} (when the id actually changed), and notifies
     * every registered {@link WorkerIdChangeListener}.
     *
     * @param id the new worker id
     * @since 1.0.0
     */
    public void setWorkerId(long id) {
        long old = this.workerId;
        this.workerId = id;
        WorkerId.bind(instanceId, id);
        if (old != id) {
            WorkerIdChangedEvent event = new WorkerIdChangedEvent(this, instanceId, old, id);
            if (eventPublisher != null) {
                eventPublisher.publishEvent(event);
            }
            for (WorkerIdChangeListener listener : listeners) {
                try {
                    listener.onChanged(event);
                } catch (Throwable ignored) {
                    // a misbehaving listener must never break the renew loop
                }
            }
        }
    }

    /**
     * Registers an additional change listener (beyond the auto-collected beans).
     *
     * @param listener the listener to add
     * @since 1.0.0
     */
    public void addListener(WorkerIdChangeListener listener) {
        listeners.add(listener);
    }

    /**
     * Clears the static {@link WorkerId} facade binding. Invoked on context shutdown
     * (registered as the holder bean's {@code destroyMethod}) so a stopped application
     * no longer reports a stale worker id through the static facade.
     *
     * @since 1.0.0
     */
    public void close() {
        WorkerId.unbind();
    }
}
