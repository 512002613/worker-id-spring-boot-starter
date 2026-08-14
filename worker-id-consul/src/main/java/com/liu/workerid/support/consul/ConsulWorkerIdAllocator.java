package com.liu.workerid.support.consul;

import com.ecwid.consul.v1.ConsulClient;
import com.ecwid.consul.v1.Response;
import com.ecwid.consul.v1.kv.model.GetValue;
import com.ecwid.consul.v1.kv.model.PutParams;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.liu.workerid.core.AllocateException;
import com.liu.workerid.core.WorkerIdAllocator;
import com.liu.workerid.support.AbstractWorkerIdAllocator;

import java.util.HashMap;
import java.util.Map;

/**
 * Consul-backed allocator using KV + Check-And-Set (CAS).
 *
 * <p>State lives in {@code <basePath>/allocations}, a JSON map of
 * {@code workerId -> {instance, ts}}. Allocation reads the map, picks the first free (or a
 * stale) slot, and CAS-writes it. A stale slot (no renewal within {@code ttl*2}) is
 * reclaimable, which also frees worker ids from crashed instances. {@code <basePath>/pref/<id>}
 * remembers this instance's last id so restarts reuse it when still free.</p>
 *
 * <p>Uses {@code consul-api} 1.4.5 (matching Consul 1.4.x).</p>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public class ConsulWorkerIdAllocator extends AbstractWorkerIdAllocator {

    private final ConsulClient consul;
    private final String basePath;
    private final String token;
    private final long staleMillis;
    private final String instanceId;
    private final ObjectMapper mapper = new ObjectMapper();
    private volatile Long claimed;

    /**
     * @param instanceId  stable identity of this process; must not be blank
     * @param host        Consul agent host
     * @param port        Consul agent port (default 8500)
     * @param basePath    KV base path for the allocation map
     * @param token       optional ACL token (may be {@code null})
     * @param ttlSeconds  renewal TTL in seconds; a slot not renewed within {@code 2*ttl} is reclaimable
     * @param workerIdBits number of bits reserved for the worker id; must be in {@code (0, 20]}
     * @throws IllegalArgumentException if {@code instanceId} is blank
     * @since 1.0.0
     */
    public ConsulWorkerIdAllocator(String instanceId, String host, int port, String basePath, String token,
                                   int ttlSeconds, int workerIdBits) {
        super(workerIdBits);
        if (instanceId == null || instanceId.trim().isEmpty()) {
            throw new IllegalArgumentException("instanceId must not be empty");
        }
        this.instanceId = instanceId.trim();
        this.consul = new ConsulClient(host, port);
        this.basePath = basePath;
        this.token = token;
        this.staleMillis = (long) ttlSeconds * 2 * 1000;
    }

    private String allocKey() {
        return basePath + "/allocations";
    }

    private String prefKey() {
        return basePath + "/pref/" + instanceId;
    }

    public static class Slot {
        @JsonProperty("instance")
        public String instance;
        @JsonProperty("ts")
        public long ts;
    }

    private static class Slots {
        Map<String, Slot> map;
        long index;
    }

    private Slots readRaw() {
        Slots s = new Slots();
        Response<GetValue> resp = consul.getKVValue(allocKey(), token);
        GetValue gv = resp.getValue();
        if (gv == null || gv.getDecodedValue() == null) {
            s.map = new HashMap<>();
            s.index = 0;
        } else {
            s.map = parse(gv.getDecodedValue());
            s.index = gv.getModifyIndex();
        }
        return s;
    }

    private Map<String, Slot> parse(String json) {
        try {
            return mapper.readValue(json, new TypeReference<Map<String, Slot>>() {
            });
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    private boolean casWrite(Map<String, Slot> map, long cas) {
        try {
            String json = mapper.writeValueAsString(map);
            PutParams params = new PutParams();
            // cas == 0 -> create only if the key does not yet exist (Consul semantics)
            params.setCas(cas <= 0 ? 0L : cas);
            Response<Boolean> r = consul.setKVValue(allocKey(), json, token, params);
            return Boolean.TRUE.equals(r.getValue());
        } catch (Exception e) {
            return false;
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
     * Claims a worker id: tries the preferred id (this instance's last one, if still free),
     * otherwise the first free slot; persists it via CAS. Remembers the choice in
     * {@code <basePath>/pref/<instanceId>} so a restart reuses it.
     *
     * @return the claimed worker id
     * @throws AllocateException if the id space is exhausted
     * @since 1.0.0
     */
    @Override
    public long allocate() throws AllocateException {
        Long preferred = readPreferred();
        if (preferred != null && preferred >= 0 && preferred <= maxWorkerId && tryClaim(preferred)) {
            claimed = preferred;
            writePreferred(preferred);
            return preferred;
        }
        for (int attempt = 0; attempt <= maxWorkerId; attempt++) {
            Slots slots = readRaw();
            long[] occupied = new long[slots.map.size()];
            int i = 0;
            for (String key : slots.map.keySet()) {
                try {
                    occupied[i++] = Long.parseLong(key);
                } catch (NumberFormatException ignored) {
                }
            }
            int free = firstFree(occupied);
            if (free < 0) {
                break;
            }
            if (tryClaim(free)) {
                claimed = (long) free;
                writePreferred((long) free);
                return free;
            }
        }
        throw new AllocateException("no free worker id in consul namespace " + basePath);
    }

    private boolean tryClaim(long id) {
        Slots slots = readRaw();
        Slot existing = slots.map.get(String.valueOf(id));
        if (existing != null && !existing.instance.equals(instanceId) && !isStale(existing)) {
            return false;
        }
        slots.map.put(String.valueOf(id), newSlot());
        return casWrite(slots.map, slots.index);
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
        Slots slots = readRaw();
        Slot s = slots.map.get(String.valueOf(claimed));
        if (s == null || (!s.instance.equals(instanceId) && !isStale(s))) {
            return reallocate();
        }
        s.ts = System.currentTimeMillis();
        // A failed CAS means another instance reclaimed the slot underneath us (TOCTOU).
        // Re-read and, if we no longer own it, reallocate instead of silently keeping a
        // duplicate worker id.
        if (!casWrite(slots.map, slots.index)) {
            Slots again = readRaw();
            Slot a = again.map.get(String.valueOf(claimed));
            if (a == null || !a.instance.equals(instanceId)) {
                return reallocate();
            }
        }
        return -1;
    }

    private long reallocate() throws AllocateException {
        return allocate();
    }

    /**
     * Removes this instance's slot from the allocation map and deletes its preferred-id key.
     * Called on graceful shutdown via {@code destroyMethod="release"}.
     *
     * @since 1.0.0
     */
    @Override
    public void release() {
        if (claimed == null) {
            return;
        }
        Slots slots = readRaw();
        Slot s = slots.map.get(String.valueOf(claimed));
        if (s != null && s.instance.equals(instanceId)) {
            slots.map.remove(String.valueOf(claimed));
            casWrite(slots.map, slots.index);
        }
        consul.deleteKVValue(prefKey(), token);
        claimed = null;
    }

    private Long readPreferred() {
        Response<GetValue> resp = consul.getKVValue(prefKey(), token);
        GetValue gv = resp.getValue();
        if (gv == null || gv.getDecodedValue() == null) {
            return null;
        }
        try {
            return Long.parseLong(gv.getDecodedValue().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void writePreferred(long id) {
        consul.setKVValue(prefKey(), String.valueOf(id), token, new PutParams());
    }
}
