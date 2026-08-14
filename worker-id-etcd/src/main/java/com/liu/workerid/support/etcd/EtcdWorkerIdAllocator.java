package com.liu.workerid.support.etcd;

import com.liu.workerid.core.AllocateException;
import com.liu.workerid.core.WorkerIdAllocator;
import com.liu.workerid.support.AbstractWorkerIdAllocator;
import io.etcd.jetcd.ByteSequence;
import io.etcd.jetcd.Client;
import io.etcd.jetcd.KeyValue;
import io.etcd.jetcd.kv.GetResponse;
import io.etcd.jetcd.options.GetOption;
import io.etcd.jetcd.options.PutOption;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

/**
 * Etcd-backed allocator using leases for liveness.
 *
 * <p>Each instance writes a key {@code <basePath>/<instanceId>} whose value is its worker id,
 * bound to a lease. Etcd auto-deletes the key when the lease expires, so a crashed instance
 * frees its id. Allocation lists live keys (prefix scan), picks the first free id, writes the
 * key with a fresh lease, and verifies no other live key holds the same id. Renewal grants a
 * new lease and re-puts the key before the old one expires.</p>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public class EtcdWorkerIdAllocator extends AbstractWorkerIdAllocator {

    private final Client client;
    private final String basePath;
    private final long leaseTtlSeconds;
    private final String instanceId = UUID.randomUUID().toString();
    private volatile Long claimed;
    private volatile long currentLeaseId = 0L;

    /**
     * @param endpoints      comma-separated etcd endpoints (e.g. {@code http://127.0.0.1:2379})
     * @param basePath       key prefix for the worker-id namespace
     * @param leaseTtlSeconds lease TTL in seconds; the key is deleted when the lease expires
     * @param workerIdBits   number of bits reserved for the worker id; must be in {@code (0, 20]}
     * @since 1.0.0
     */
    public EtcdWorkerIdAllocator(String endpoints, String basePath, long leaseTtlSeconds, int workerIdBits) {
        super(workerIdBits);
        this.basePath = basePath.endsWith("/") ? basePath.substring(0, basePath.length() - 1) : basePath;
        this.leaseTtlSeconds = leaseTtlSeconds;
        this.client = Client.builder().endpoints(endpoints.split(",")).build();
    }

    private void revokeLease(long leaseId) {
        if (leaseId <= 0) {
            return;
        }
        try {
            client.getLeaseClient().revoke(leaseId).get();
        } catch (Exception ignored) {
            // best effort
        }
    }

    private ByteSequence bs(String s) {
        return ByteSequence.from(s, StandardCharsets.UTF_8);
    }

    private String key() {
        return basePath + "/" + instanceId;
    }

    /**
     * Lists live keys (prefix scan), picks the first free id, writes it with a fresh lease,
     * and verifies no other live key holds the same id; on conflict it removes the key,
     * revokes the lease, and retries. The instance id is a random UUID (not stable across
     * restarts), so the claim is effectively ephemeral.
     *
     * @return the claimed worker id
     * @throws AllocateException if the id space is exhausted or etcd is unreachable
     * @since 1.0.0
     */
    @Override
    public long allocate() throws AllocateException {
        for (int attempt = 0; attempt <= maxWorkerId; attempt++) {
            long[] occupied = listOccupied();
            int free = firstFree(occupied);
            if (free < 0) {
                break;
            }
            long lease = grantLease();
            try {
                client.getKVClient().put(bs(key()), bs(String.valueOf(free)),
                        PutOption.newBuilder().withLeaseId(lease).build()).get();
            } catch (InterruptedException | ExecutionException e) {
                revokeLease(lease);
                throw new AllocateException("failed to write worker id to etcd", e);
            }
            if (!workerIdTakenByOther(free)) {
                claimed = (long) free;
                currentLeaseId = lease;
                return free;
            }
            // conflict: remove the key and revoke the lease we just granted (avoid leaks)
            try {
                client.getKVClient().delete(bs(key())).get();
            } catch (Exception ignored) {
                // best effort
            }
            revokeLease(lease);
        }
        throw new AllocateException("no free worker id in etcd namespace " + basePath);
    }

    private long[] listOccupied() throws AllocateException {
        try {
            GetResponse resp = client.getKVClient().get(bs(basePath + "/"),
                    GetOption.newBuilder().withPrefix(bs(basePath + "/")).build()).get();
            List<KeyValue> kvs = resp.getKvs();
            long[] arr = new long[kvs.size()];
            int i = 0;
            for (KeyValue kv : kvs) {
                try {
                    arr[i++] = Long.parseLong(new String(kv.getValue().getBytes(), StandardCharsets.UTF_8));
                } catch (Exception ignored) {
                }
            }
            return arr;
        } catch (InterruptedException | ExecutionException e) {
            throw new AllocateException("failed to list worker ids from etcd", e);
        }
    }

    private boolean workerIdTakenByOther(long id) throws AllocateException {
        try {
            GetResponse resp = client.getKVClient().get(bs(basePath + "/"),
                    GetOption.newBuilder().withPrefix(bs(basePath + "/")).build()).get();
            for (KeyValue kv : resp.getKvs()) {
                if (new String(kv.getKey().getBytes(), StandardCharsets.UTF_8).equals(key())) {
                    continue;
                }
                try {
                    if (Long.parseLong(new String(kv.getValue().getBytes(), StandardCharsets.UTF_8)) == id) {
                        return true;
                    }
                } catch (Exception ignored) {
                }
            }
            return false;
        } catch (InterruptedException | ExecutionException e) {
            throw new AllocateException("failed to check worker id in etcd", e);
        }
    }

    private long grantLease() throws AllocateException {
        try {
            return client.getLeaseClient().grant(leaseTtlSeconds).get().getID();
        } catch (InterruptedException | ExecutionException e) {
            throw new AllocateException("failed to grant etcd lease", e);
        }
    }

    /**
     * If our key still exists, grants a new lease and re-puts the key before revoking the
     * previous lease (avoiding leaks); if the key is gone, re-allocates.
     *
     * @return {@code -1} when healthy and unchanged, or a new id after a reclaim
     * @throws AllocateException if reallocation or lease renewal failed
     * @since 1.0.0
     */
    @Override
    public long renew() throws AllocateException {
        if (claimed == null) {
            return -1;
        }
        try {
            GetResponse resp = client.getKVClient().get(bs(key())).get();
            if (resp.getCount() == 0) {
                return allocate();
            }
        } catch (InterruptedException | ExecutionException e) {
            throw new AllocateException("failed to check etcd key", e);
        }
        long oldLease = currentLeaseId;
        long lease = grantLease();
        try {
            client.getKVClient().put(bs(key()), bs(String.valueOf(claimed)),
                    PutOption.newBuilder().withLeaseId(lease).build()).get();
            currentLeaseId = lease;
        } catch (InterruptedException | ExecutionException e) {
            revokeLease(lease);
            throw new AllocateException("failed to renew etcd lease", e);
        }
        // The key is now bound to the new lease; revoke the previous one to avoid leaks.
        revokeLease(oldLease);
        return -1;
    }

    /**
     * Revokes the lease, deletes the key, and closes the etcd client. Called on graceful
     * shutdown via {@code destroyMethod="release"}.
     *
     * @since 1.0.0
     */
    @Override
    public void release() {
        if (claimed == null) {
            return;
        }
        revokeLease(currentLeaseId);
        try {
            client.getKVClient().delete(bs(key())).get();
        } catch (Exception ignored) {
        }
        try {
            client.close();
        } catch (Exception ignored) {
        }
        claimed = null;
    }

    /**
     * @return {@code false} — the instance id is a random UUID, so the claim is not stable
     * @since 1.0.0
     */
    @Override
    public boolean isStable() {
        return false;
    }
}
