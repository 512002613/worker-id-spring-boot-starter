package com.liu.workerid.support.nacos;

import com.alibaba.nacos.api.NacosFactory;
import com.alibaba.nacos.api.config.ConfigService;
import com.alibaba.nacos.api.exception.NacosException;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.liu.workerid.core.AllocateException;
import com.liu.workerid.core.WorkerIdAllocator;
import com.liu.workerid.support.AbstractWorkerIdAllocator;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Nacos-backed allocator using config CAS ({@code publishConfigCas}).
 *
 * <p>State lives in one config {@code dataId} as a JSON map of
 * {@code workerId -> {instance, ts}}. Allocation reads the map, picks the first free (or
 * stale) slot, and CAS-writes it using the md5 of the content it just read. A stale slot
 * (no renewal within {@code ttl*2}) is reclaimable, freeing ids from crashed instances.</p>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public class NacosWorkerIdAllocator extends AbstractWorkerIdAllocator {

    private final ConfigService config;
    private final String dataId;
    private final String group;
    private final long staleMillis;
    private final String instanceId;
    private final ObjectMapper mapper = new ObjectMapper();
    private volatile Long claimed;

    /**
     * @param instanceId  stable identity of this process; must not be blank
     * @param serverAddr  Nacos server address (e.g. {@code 127.0.0.1:8848})
     * @param namespace   optional namespace id (may be {@code null})
     * @param group       config group
     * @param dataId      config dataId holding the allocation map
     * @param username    optional auth username (may be {@code null})
     * @param password    optional auth password (may be {@code null})
     * @param ttlSeconds  renewal TTL in seconds; a slot not renewed within {@code 2*ttl} is reclaimable
     * @param workerIdBits number of bits reserved for the worker id; must be in {@code (0, 20]}
     * @throws IllegalArgumentException if {@code instanceId} is blank
     * @throws AllocateException if the Nacos {@link ConfigService} cannot be created
     * @since 1.0.0
     */
    public NacosWorkerIdAllocator(String instanceId, String serverAddr, String namespace, String group, String dataId,
                                 String username, String password, long ttlSeconds, int workerIdBits)
            throws AllocateException {
        super(workerIdBits);
        if (instanceId == null || instanceId.trim().isEmpty()) {
            throw new IllegalArgumentException("instanceId must not be empty");
        }
        this.instanceId = instanceId.trim();
        this.group = group;
        this.dataId = dataId;
        this.staleMillis = ttlSeconds * 2 * 1000;
        Properties props = new Properties();
        props.setProperty("serverAddr", serverAddr);
        if (namespace != null && !namespace.isEmpty()) {
            props.setProperty("namespace", namespace);
        }
        if (username != null && !username.isEmpty()) {
            props.setProperty("username", username);
        }
        if (password != null && !password.isEmpty()) {
            props.setProperty("password", password);
        }
        try {
            this.config = NacosFactory.createConfigService(props);
        } catch (NacosException e) {
            throw new AllocateException("failed to create Nacos ConfigService for " + serverAddr, e);
        }
    }

    public static class Slot {
        @JsonProperty("instance")
        public String instance;
        @JsonProperty("ts")
        public long ts;
    }

    private static class Content {
        Map<String, Slot> slots = new HashMap<>();
        String md5 = md5Hex("");
    }

    private Content readContent() throws AllocateException {
        try {
            String raw = config.getConfig(dataId, group, 3000);
            Content c = new Content();
            c.md5 = md5Hex(raw == null ? "" : raw);
            if (raw != null && !raw.isEmpty()) {
                c.slots = mapper.readValue(raw, new TypeReference<Map<String, Slot>>() {
                });
            }
            return c;
        } catch (NacosException e) {
            throw new AllocateException("failed to read nacos config " + dataId, e);
        } catch (Exception e) {
            return new Content();
        }
    }

    private boolean casWrite(Map<String, Slot> slots, String prevMd5) throws AllocateException {
        try {
            String json = mapper.writeValueAsString(slots);
            return config.publishConfigCas(dataId, group, json, prevMd5);
        } catch (Exception e) {
            throw new AllocateException("failed to publish nacos config " + dataId, e);
        }
    }

    private static String md5Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] dig = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(dig.length * 2);
            for (byte b : dig) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private boolean isStale(Slot s) {
        return System.currentTimeMillis() - s.ts > staleMillis;
    }

    private Slot newSlot() {
        Slot s = new Slot();
        s.instance = instanceId;
        s.ts = System.currentTimeMillis();
        return s;
    }

    /**
     * Claims a worker id: picks the first free (or stale) slot and CAS-writes it using the
     * md5 of the content just read. Repeats until success or the id space is exhausted.
     *
     * @return the claimed worker id
     * @throws AllocateException if the id space is exhausted or Nacos is unreachable
     * @since 1.0.0
     */
    @Override
    public long allocate() throws AllocateException {
        for (int attempt = 0; attempt <= maxWorkerId; attempt++) {
            Content c = readContent();
            long[] occupied = new long[c.slots.size()];
            int i = 0;
            for (String k : c.slots.keySet()) {
                try {
                    occupied[i++] = Long.parseLong(k);
                } catch (NumberFormatException ignored) {
                }
            }
            int free = firstFree(occupied);
            if (free < 0) {
                break;
            }
            Slot existing = c.slots.get(String.valueOf(free));
            if (existing != null && !existing.instance.equals(instanceId) && !isStale(existing)) {
                continue;
            }
            c.slots.put(String.valueOf(free), newSlot());
            if (casWrite(c.slots, c.md5)) {
                claimed = (long) free;
                return free;
            }
        }
        throw new AllocateException("no free worker id in nacos config " + dataId);
    }

    /**
     * Refreshes the claim's timestamp. Reallocates if the slot was lost or stolen; if a CAS
     * write fails (another instance reclaimed underneath us — a TOCTOU), it re-reads and
     * reallocates rather than keeping a duplicate id.
     *
     * @return {@code -1} when healthy and unchanged, or a new id after a reclaim
     * @throws AllocateException if reallocation failed
     * @since 1.0.0
     */
    @Override
    public long renew() throws AllocateException {
        if (claimed == null) {
            return -1;
        }
        Content c = readContent();
        Slot s = c.slots.get(String.valueOf(claimed));
        if (s == null || (!s.instance.equals(instanceId) && !isStale(s))) {
            return allocate();
        }
        s.ts = System.currentTimeMillis();
        // A failed CAS means another instance reclaimed the slot underneath us (TOCTOU).
        // Re-read and, if we no longer own it, reallocate instead of silently keeping a
        // duplicate worker id.
        if (!casWrite(c.slots, c.md5)) {
            Content again = readContent();
            Slot a = again.slots.get(String.valueOf(claimed));
            if (a == null || !a.instance.equals(instanceId)) {
                return allocate();
            }
        }
        return -1;
    }

    /**
     * Removes this instance's slot from the allocation map (best effort). Called on graceful
     * shutdown via {@code destroyMethod="release"}.
     *
     * @since 1.0.0
     */
    @Override
    public void release() {
        if (claimed == null) {
            return;
        }
        try {
            Content c = readContent();
            Slot s = c.slots.get(String.valueOf(claimed));
            if (s != null && s.instance.equals(instanceId)) {
                c.slots.remove(String.valueOf(claimed));
                casWrite(c.slots, c.md5);
            }
        } catch (Exception ignored) {
            // best effort
        }
        claimed = null;
    }
}
