package com.liu.workerid.core;

import com.liu.workerid.autoconfigure.WorkerIdProperties;

/**
 * Pluggable factory for a {@link WorkerIdAllocator}. Each backend module contributes one
 * provider bean; the core auto-configuration selects the one whose {@link #type()} matches
 * {@link WorkerIdProperties#getType()} (case-insensitive string match).
 *
 * <p>The {@code instanceId} passed to {@link #create(WorkerIdProperties, String)} is the
 * resolved stable identity of this process (configuration value, or {@code hostname-pid}).
 * Backends that support stable reuse across restarts (Consul / Redis / Nacos) must key their
 * claim on it so a restart re-acquires the same worker id.</p>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public interface WorkerIdAllocatorProvider {

    /**
     * The backend identifier this provider handles (e.g. {@code "consul"}).
     * Must match {@link WorkerIdProperties#getType()} (case-insensitive) for the
     * provider to be selected. Conventionally equals the matching
     * {@link WorkerIdAllocatorType} name.
     *
     * @return the backend type string
     * @since 1.0.0
     */
    String type();

    /**
     * Build the {@link WorkerIdAllocator} for the given configuration and resolved instance id.
     *
     * @param properties  the resolved worker-id configuration
     * @param instanceId  the stable identity of this process (configuration value, or
     *                    {@code hostname-pid} when not configured)
     * @return a ready-to-use allocator
     * @since 1.0.0
     */
    WorkerIdAllocator create(WorkerIdProperties properties, String instanceId);
}
