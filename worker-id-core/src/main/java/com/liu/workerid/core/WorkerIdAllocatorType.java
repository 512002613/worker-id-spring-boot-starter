package com.liu.workerid.core;

/**
 * Canonical set of built-in backend identifiers.
 *
 * <p>Each backend module's {@link WorkerIdAllocatorProvider#type()} conventionally returns
 * the {@link #name()} of the matching constant, so this enum is the single source of truth
 * for the {@code worker.id.type} values understood out of the box
 * ({@code local / redis / zookeeper / consul / nacos / etcd}). Custom providers are free to
 * return any other string.</p>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public enum WorkerIdAllocatorType {
    /** Fixed worker id from configuration. Stable across restarts. */
    LOCAL,
    /** Backed by Redis (works behind any registry, including Eureka). Stable across restarts. */
    REDIS,
    /** Backed by Zookeeper ephemeral sequential nodes. Not stable across restarts. */
    ZOOKEEPER,
    /** Backed by Consul KV + sessions. Stable across restarts. */
    CONSUL,
    /** Backed by Nacos config (CAS). Stable across restarts. */
    NACOS,
    /** Backed by Etcd leases. Not stable across restarts. */
    ETCD
}
