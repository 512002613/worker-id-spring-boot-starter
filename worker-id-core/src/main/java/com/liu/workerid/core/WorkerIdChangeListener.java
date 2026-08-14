package com.liu.workerid.core;

/**
 * Notified when the effective worker id changes (e.g. after a reclaim during renewal).
 * Beans of this type are auto-collected by the core auto-configuration and registered on
 * the {@link WorkerIdHolder}; a misbehaving listener never breaks the renewal loop.
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
@FunctionalInterface
public interface WorkerIdChangeListener {
    /**
     * Invoked after the effective worker id changed.
     *
     * @param event the change event carrying the old and new worker id
     * @since 1.0.0
     */
    void onChanged(WorkerIdChangedEvent event);
}
