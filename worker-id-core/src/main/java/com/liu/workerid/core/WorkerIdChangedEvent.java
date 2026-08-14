package com.liu.workerid.core;

import org.springframework.context.ApplicationEvent;

/**
 * Event published (via {@link WorkerIdHolder}) when the effective worker id changes,
 * e.g. after a reclaim during renewal. Consume it with {@code @EventListener} or a
 * {@link WorkerIdChangeListener} bean.
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public class WorkerIdChangedEvent extends ApplicationEvent {

    private static final long serialVersionUID = 1L;

    private final String instanceId;
    private final long oldWorkerId;
    private final long newWorkerId;

    /**
     * @param source      the event source (the {@link WorkerIdHolder})
     * @param instanceId  the stable identity of the process
     * @param oldWorkerId the previously effective worker id ({@code -1} on first allocation)
     * @param newWorkerId the newly effective worker id
     * @since 1.0.0
     */
    public WorkerIdChangedEvent(Object source, String instanceId, long oldWorkerId, long newWorkerId) {
        super(source);
        this.instanceId = instanceId;
        this.oldWorkerId = oldWorkerId;
        this.newWorkerId = newWorkerId;
    }

    /**
     * @return the stable identity of the process whose worker id changed
     * @since 1.0.0
     */
    public String getInstanceId() {
        return instanceId;
    }

    /**
     * @return the worker id before the change ({@code -1} on first allocation)
     * @since 1.0.0
     */
    public long getOldWorkerId() {
        return oldWorkerId;
    }

    /**
     * @return the worker id after the change
     * @since 1.0.0
     */
    public long getNewWorkerId() {
        return newWorkerId;
    }
}
