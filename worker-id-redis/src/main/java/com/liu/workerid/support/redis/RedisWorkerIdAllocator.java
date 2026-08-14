package com.liu.workerid.support.redis;

import com.liu.workerid.core.AllocateException;
import com.liu.workerid.core.WorkerIdAllocator;
import com.liu.workerid.support.AbstractWorkerIdAllocator;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Redis-backed allocator. Works behind <em>any</em> service registry (including Eureka,
 * which has no coordination primitive of its own), as long as a shared Redis is available.
 *
 * <p>Strategy: a per-slot key {@code <prefix>:slot:<id>} holds the owning instance id with a
 * TTL; a {@code <prefix>:slots} set tracks the allocated ids. Allocation reclaims a slot
 * already tagged with this instance id (stable across restarts when the instance id is
 * stable), otherwise grabs the first free slot via {@code SET NX}. Renewal refreshes the TTL;
 * if the slot was lost it reclaims a fresh one.</p>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public class RedisWorkerIdAllocator extends AbstractWorkerIdAllocator {

    private final StringRedisTemplate redis;
    private final String prefix;
    private final long ttlSeconds;
    private final String instanceId;
    private volatile Long claimed;

    /**
     * @param instanceId   stable identity of this process; must not be blank
     * @param redis        the shared {@link StringRedisTemplate}
     * @param prefix       key prefix for the worker-id namespace
     * @param ttlSeconds   TTL (seconds) of the claimed slot key (set TTL is {@code 2*ttl})
     * @throws IllegalArgumentException if {@code instanceId} is blank
     * @since 1.0.0
     */
    public RedisWorkerIdAllocator(String instanceId, StringRedisTemplate redis, String prefix, long ttlSeconds) {
        this(instanceId, redis, prefix, ttlSeconds, 10);
    }

    /**
     * @param instanceId    stable identity of this process; must not be blank
     * @param redis         the shared {@link StringRedisTemplate}
     * @param prefix        key prefix for the worker-id namespace
     * @param ttlSeconds    TTL (seconds) of the claimed slot key (set TTL is {@code 2*ttl})
     * @param workerIdBits  number of bits reserved for the worker id; must be in {@code (0, 20]}
     * @throws IllegalArgumentException if {@code instanceId} is blank
     * @since 1.0.0
     */
    public RedisWorkerIdAllocator(String instanceId, StringRedisTemplate redis, String prefix, long ttlSeconds, int workerIdBits) {
        super(workerIdBits);
        if (instanceId == null || instanceId.trim().isEmpty()) {
            throw new IllegalArgumentException("instanceId must not be empty");
        }
        this.instanceId = instanceId.trim();
        this.redis = redis;
        this.prefix = prefix;
        this.ttlSeconds = ttlSeconds;
    }

    private String slotsKey() {
        return prefix + ":slots";
    }

    private String slotKey(long id) {
        return prefix + ":slot:" + id;
    }

    /**
     * Claims a worker id via {@link #claim()}: reuses a slot already tagged with this
     * instance id (stable across restarts), otherwise grabs the first free slot with
     * {@code SET NX}.
     *
     * @return the claimed worker id
     * @throws AllocateException if the id space is exhausted
     * @since 1.0.0
     */
    @Override
    public long allocate() throws AllocateException {
        Long id = claim();
        if (id == null) {
            throw new AllocateException("no free worker id in redis namespace " + prefix);
        }
        claimed = id;
        return id;
    }

    private Long claim() {
        // Bounded retry (no recursion): worst case we scan the whole id space once.
        for (int attempt = 0; attempt <= maxWorkerId; attempt++) {
            Set<String> slots = redis.opsForSet().members(slotsKey());
            if (slots != null) {
                for (String s : slots) {
                    Long id = safeParse(s);
                    if (id == null) {
                        // garbage entry (non-numeric) -> drop it
                        redis.opsForSet().remove(slotsKey(), s);
                        continue;
                    }
                    String owner = redis.opsForValue().get(slotKey(id));
                    if (instanceId.equals(owner)) {
                        // 1) reuse a slot already tagged with this instance id (stable across restarts)
                        redis.expire(slotKey(id), ttlSeconds, TimeUnit.SECONDS);
                        redis.expire(slotsKey(), ttlSeconds * 2, TimeUnit.SECONDS);
                        return id;
                    }
                    if (owner == null) {
                        // 2) slot key expired but the set entry lingered (the [ttl, 2*ttl] window):
                        //    prune the ghost so the id becomes reusable immediately instead of
                        //    being reserved until the set itself expires.
                        redis.opsForSet().remove(slotsKey(), s);
                    }
                }
            }
            // 3) find a free slot among the (now cleaned) set members still owned by others
            Set<String> current = redis.opsForSet().members(slotsKey());
            long[] occupied = new long[current == null ? 0 : current.size()];
            int i = 0;
            if (current != null) {
                for (String s : current) {
                    Long id = safeParse(s);
                    if (id != null) {
                        occupied[i++] = id;
                    }
                }
            }
            int free = firstFree(occupied);
            if (free < 0) {
                return null;
            }
            // 4) CAS: take the slot only if nobody owns it
            Boolean ok = redis.opsForValue().setIfAbsent(slotKey(free), instanceId, ttlSeconds, TimeUnit.SECONDS);
            if (Boolean.TRUE.equals(ok)) {
                redis.opsForSet().add(slotsKey(), String.valueOf(free));
                redis.expire(slotsKey(), ttlSeconds * 2, TimeUnit.SECONDS);
                return (long) free;
            }
            // someone grabbed it concurrently; loop and retry with a fresh read
        }
        return null;
    }

    /**
     * Refreshes the slot TTL while this instance still owns it; if the slot was lost
     * (key expired or taken), reclaims a fresh one.
     *
     * @return {@code -1} when healthy and unchanged, or a new id after a reclaim
     * @throws AllocateException if reclamation failed
     * @since 1.0.0
     */
    @Override
    public long renew() throws AllocateException {
        if (claimed == null) {
            return -1;
        }
        if (instanceId.equals(redis.opsForValue().get(slotKey(claimed)))) {
            redis.expire(slotKey(claimed), ttlSeconds, TimeUnit.SECONDS);
            redis.expire(slotsKey(), ttlSeconds * 2, TimeUnit.SECONDS);
            return -1;
        }
        // lost the slot -> reclaim a new one
        Long id = claim();
        if (id == null) {
            throw new AllocateException("renew failed: no free worker id in redis namespace " + prefix);
        }
        claimed = id;
        return id;
    }

    /**
     * Deletes the slot key and removes the id from the slots set (only if still owned by
     * this instance). Called on graceful shutdown via {@code destroyMethod="release"}.
     *
     * @since 1.0.0
     */
    @Override
    public void release() {
        if (claimed == null) {
            return;
        }
        if (instanceId.equals(redis.opsForValue().get(slotKey(claimed)))) {
            redis.delete(slotKey(claimed));
            redis.opsForSet().remove(slotsKey(), String.valueOf(claimed));
        }
        claimed = null;
    }

    private static Long safeParse(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
