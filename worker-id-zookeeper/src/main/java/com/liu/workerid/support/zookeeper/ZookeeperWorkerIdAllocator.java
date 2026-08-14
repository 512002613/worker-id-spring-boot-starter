package com.liu.workerid.support.zookeeper;

import com.liu.workerid.core.AllocateException;
import com.liu.workerid.core.WorkerIdAllocator;
import com.liu.workerid.support.AbstractWorkerIdAllocator;
import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.CuratorFrameworkFactory;
import org.apache.curator.retry.ExponentialBackoffRetry;
import org.apache.zookeeper.CreateMode;

import java.util.List;

/**
 * Allocates a worker id from Zookeeper using an ephemeral sequential node.
 *
 * <p>Each instance creates {@code <basePath>/worker-<seq>} (EPHEMERAL_SEQUENTIAL). The
 * sequence number modulo the id space gives the worker id. A collision check avoids two
 * nodes mapping to the same id. Because the node is ephemeral, the claim is released
 * automatically when the session (process) ends, so the id is <em>not</em> stable across
 * restarts. The renewal scheduler re-creates the node if it disappears.</p>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
public class ZookeeperWorkerIdAllocator extends AbstractWorkerIdAllocator {

    private final CuratorFramework curator;
    private final String basePath;
    private final boolean ownedClient;
    private volatile String ourNode;
    private volatile long workerId = -1;

    /**
     * Creates and owns a new {@link CuratorFramework} client.
     *
     * @param connectString         Zookeeper connection string
     * @param basePath              parent znode path for worker nodes
     * @param sessionTimeoutMs      session timeout in milliseconds
     * @param connectionTimeoutMs   connection timeout in milliseconds
     * @param workerIdBits          number of bits reserved for the worker id; must be in {@code (0, 20]}
     * @since 1.0.0
     */
    public ZookeeperWorkerIdAllocator(String connectString, String basePath,
                                      int sessionTimeoutMs, int connectionTimeoutMs, int workerIdBits) {
        super(workerIdBits);
        this.basePath = basePath;
        this.curator = CuratorFrameworkFactory.builder()
                .connectString(connectString)
                .sessionTimeoutMs(sessionTimeoutMs)
                .connectionTimeoutMs(connectionTimeoutMs)
                .retryPolicy(new ExponentialBackoffRetry(1000, 3))
                .build();
        this.curator.start();
        this.ownedClient = true;
    }

    /**
     * Uses a caller-provided {@link CuratorFramework} (which will NOT be closed on release).
     *
     * @param curator      an already-started Curator client
     * @param basePath     parent znode path for worker nodes
     * @param workerIdBits number of bits reserved for the worker id; must be in {@code (0, 20]}
     * @since 1.0.0
     */
    public ZookeeperWorkerIdAllocator(CuratorFramework curator, String basePath, int workerIdBits) {
        super(workerIdBits);
        this.curator = curator;
        this.basePath = basePath;
        this.ownedClient = false;
    }

    /**
     * Creates an ephemeral sequential node and derives the worker id from its sequence number
     * modulo the id space, retrying on collision. The claim is released automatically when the
     * session ends (not stable across restarts).
     *
     * @return the claimed worker id
     * @throws AllocateException if the id space is exhausted or Zookeeper is unreachable
     * @since 1.0.0
     */
    @Override
    public long allocate() throws AllocateException {
        for (int attempt = 0; attempt <= maxWorkerId; attempt++) {
            try {
                ensureBasePath();
                ourNode = curator.create().withMode(CreateMode.EPHEMERAL_SEQUENTIAL)
                        .forPath(basePath + "/worker-", new byte[0]);
                long id = parseSeq(ourNode) % (maxWorkerId + 1);
                if (slotFree(id)) {
                    workerId = id;
                    return id;
                }
                curator.delete().forPath(ourNode);
                ourNode = null;
            } catch (Exception e) {
                throw new AllocateException("failed to allocate worker id from zookeeper " + basePath, e);
            }
        }
        throw new AllocateException("no free worker id in zookeeper namespace " + basePath);
    }

    private void ensureBasePath() throws Exception {
        if (curator.checkExists().forPath(basePath) == null) {
            try {
                curator.create().creatingParentsIfNeeded().forPath(basePath);
            } catch (Exception ignored) {
                // race: another instance created it
            }
        }
    }

    private long parseSeq(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        String seqStr = name.startsWith("worker-") ? name.substring("worker-".length()) : name;
        return Long.parseLong(seqStr);
    }

    private boolean slotFree(long id) throws Exception {
        List<String> children = curator.getChildren().forPath(basePath);
        String ourName = ourNode == null ? "" : ourNode.substring(ourNode.lastIndexOf('/') + 1);
        for (String child : children) {
            if (child.equals(ourName)) {
                continue;
            }
            try {
                long seq = parseSeq(child);
                if (seq % (maxWorkerId + 1) == id) {
                    return false;
                }
            } catch (NumberFormatException ignored) {
                // ignore non-matching children
            }
        }
        return true;
    }

    /**
     * Checks whether our ephemeral node is still alive; if it disappeared, re-allocates.
     *
     * @return {@code -1} when healthy and unchanged, or a new id after a reclaim
     * @throws AllocateException if reallocation failed
     * @since 1.0.0
     */
    @Override
    public long renew() throws AllocateException {
        try {
            if (ourNode != null && curator.checkExists().forPath(ourNode) != null) {
                return -1; // node (and therefore the claim) is still alive
            }
        } catch (Exception ignored) {
            // treat as lost and re-allocate
        }
        return allocate();
    }

    /**
     * Deletes our ephemeral node and closes the owned client (if we created it). Called on
     * graceful shutdown via {@code destroyMethod="release"}; for ephemeral nodes the session
     * loss already frees the claim, so this is best-effort cleanup.
     *
     * @since 1.0.0
     */
    @Override
    public void release() {
        if (ourNode != null) {
            try {
                curator.delete().forPath(ourNode);
            } catch (Exception ignored) {
                // already gone
            }
            ourNode = null;
        }
        if (ownedClient) {
            curator.close();
        }
    }

    /**
     * @return {@code false} — ephemeral nodes make the id unpredictable across restarts
     * @since 1.0.0
     */
    @Override
    public boolean isStable() {
        return false;
    }
}
