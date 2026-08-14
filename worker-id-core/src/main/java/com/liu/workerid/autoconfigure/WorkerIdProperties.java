package com.liu.workerid.autoconfigure;

import com.liu.workerid.core.WorkerIdAllocatorType;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for the worker id starter.
 *
 * <p>Prefix: {@code worker.id}. Every property below maps to a {@code worker.id.*} key in your
 * {@code application.yml} / {@code application.properties}.</p>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
@ConfigurationProperties(prefix = "worker.id")
public class WorkerIdProperties {

    /**
     * Backend used to allocate the worker id. One of {@code local / redis / zookeeper /
     * consul / nacos / etcd}, or any custom value provided by a
     * {@link com.liu.workerid.core.WorkerIdAllocatorProvider}.
     */
    private String type = WorkerIdAllocatorType.LOCAL.name();

    /**
     * Bits reserved for the worker id. The maximum number of workers is
     * {@code 2^workerIdBits - 1} (default 10 &rarr; 1023). Must be in {@code (0, 20]}.
     */
    private int workerIdBits = 10;

    /**
     * Stable identity of this instance, used as the claim key for stable backends (Redis /
     * Consul / Nacos). If blank, falls back to {@code <hostname>-<pid>}.
     */
    private String instanceId;

    /** Enable the background renewal / keep-alive scheduler. Default {@code true}. */
    private boolean renewEnabled = true;

    /** Renewal interval in milliseconds. Default {@code 10000}. */
    private long renewIntervalMs = 10000;

    /** Configuration for {@code type=local}. */
    private final Local local = new Local();
    /** Configuration for {@code type=redis}. */
    private final Redis redis = new Redis();
    /** Configuration for {@code type=zookeeper}. */
    private final Zookeeper zookeeper = new Zookeeper();
    /** Configuration for {@code type=consul}. */
    private final Consul consul = new Consul();
    /** Configuration for {@code type=nacos}. */
    private final Nacos nacos = new Nacos();
    /** Configuration for {@code type=etcd}. */
    private final Etcd etcd = new Etcd();

    /**
     * @return the configured backend type (e.g. {@code "consul"})
     * @since 1.0.0
     */
    public String getType() {
        return type;
    }

    /**
     * @param type the backend type to use
     * @since 1.0.0
     */
    public void setType(String type) {
        this.type = type;
    }

    /**
     * @return the number of bits reserved for the worker id
     * @since 1.0.0
     */
    public int getWorkerIdBits() {
        return workerIdBits;
    }

    /**
     * @param workerIdBits the number of bits reserved for the worker id (must be in {@code (0, 20]})
     * @since 1.0.0
     */
    public void setWorkerIdBits(int workerIdBits) {
        this.workerIdBits = workerIdBits;
    }

    /**
     * @return the configured stable instance id, or {@code null} if it should be derived
     * @since 1.0.0
     */
    public String getInstanceId() {
        return instanceId;
    }

    /**
     * @param instanceId the stable instance id to use (blank &rarr; {@code hostname-pid})
     * @since 1.0.0
     */
    public void setInstanceId(String instanceId) {
        this.instanceId = instanceId;
    }

    /**
     * @return whether the renewal scheduler is enabled
     * @since 1.0.0
     */
    public boolean isRenewEnabled() {
        return renewEnabled;
    }

    /**
     * @param renewEnabled whether to enable the renewal scheduler
     * @since 1.0.0
     */
    public void setRenewEnabled(boolean renewEnabled) {
        this.renewEnabled = renewEnabled;
    }

    /**
     * @return the renewal interval in milliseconds
     * @since 1.0.0
     */
    public long getRenewIntervalMs() {
        return renewIntervalMs;
    }

    /**
     * @param renewIntervalMs the renewal interval in milliseconds
     * @since 1.0.0
     */
    public void setRenewIntervalMs(long renewIntervalMs) {
        this.renewIntervalMs = renewIntervalMs;
    }

    /**
     * @return the {@code type=local} settings
     * @since 1.0.0
     */
    public Local getLocal() {
        return local;
    }

    /**
     * @return the {@code type=redis} settings
     * @since 1.0.0
     */
    public Redis getRedis() {
        return redis;
    }

    /**
     * @return the {@code type=zookeeper} settings
     * @since 1.0.0
     */
    public Zookeeper getZookeeper() {
        return zookeeper;
    }

    /**
     * @return the {@code type=consul} settings
     * @since 1.0.0
     */
    public Consul getConsul() {
        return consul;
    }

    /**
     * @return the {@code type=nacos} settings
     * @since 1.0.0
     */
    public Nacos getNacos() {
        return nacos;
    }

    /**
     * @return the {@code type=etcd} settings
     * @since 1.0.0
     */
    public Etcd getEtcd() {
        return etcd;
    }

    /** Settings used when {@code worker.id.type=local}. */
    public static class Local {
        /** Fixed worker id used when {@code type=local}. Default {@code 0}. */
        private long workerId = 0;

        /**
         * @return the fixed worker id
         * @since 1.0.0
         */
        public long getWorkerId() {
            return workerId;
        }

        /**
         * @param workerId the fixed worker id (must be within the id space)
         * @since 1.0.0
         */
        public void setWorkerId(long workerId) {
            this.workerId = workerId;
        }
    }

    /** Settings used when {@code worker.id.type=redis}. */
    public static class Redis {
        /** Redis key prefix for the worker-id namespace. Default {@code workerid:workers}. */
        private String keyPrefix = "workerid:workers";
        /** TTL (seconds) of a claimed slot key; the slots set TTL is {@code 2 * ttl}. Default {@code 30}. */
        private long ttlSeconds = 30;

        /**
         * @return the Redis key prefix
         * @since 1.0.0
         */
        public String getKeyPrefix() {
            return keyPrefix;
        }

        /**
         * @param keyPrefix the Redis key prefix
         * @since 1.0.0
         */
        public void setKeyPrefix(String keyPrefix) {
            this.keyPrefix = keyPrefix;
        }

        /**
         * @return the slot key TTL in seconds
         * @since 1.0.0
         */
        public long getTtlSeconds() {
            return ttlSeconds;
        }

        /**
         * @param ttlSeconds the slot key TTL in seconds
         * @since 1.0.0
         */
        public void setTtlSeconds(long ttlSeconds) {
            this.ttlSeconds = ttlSeconds;
        }
    }

    /** Settings used when {@code worker.id.type=zookeeper}. */
    public static class Zookeeper {
        /** Zookeeper connection string. Default {@code 127.0.0.1:2181}. */
        private String connectString = "127.0.0.1:2181";
        /** Parent znode path for worker nodes. Default {@code /workerid/workers}. */
        private String basePath = "/workerid/workers";
        /** Zookeeper session timeout in milliseconds. Default {@code 60000}. */
        private int sessionTimeoutMs = 60000;
        /** Zookeeper connection timeout in milliseconds. Default {@code 10000}. */
        private int connectionTimeoutMs = 10000;

        /**
         * @return the Zookeeper connection string
         * @since 1.0.0
         */
        public String getConnectString() {
            return connectString;
        }

        /**
         * @param connectString the Zookeeper connection string
         * @since 1.0.0
         */
        public void setConnectString(String connectString) {
            this.connectString = connectString;
        }

        /**
         * @return the parent znode path
         * @since 1.0.0
         */
        public String getBasePath() {
            return basePath;
        }

        /**
         * @param basePath the parent znode path
         * @since 1.0.0
         */
        public void setBasePath(String basePath) {
            this.basePath = basePath;
        }

        /**
         * @return the session timeout in milliseconds
         * @since 1.0.0
         */
        public int getSessionTimeoutMs() {
            return sessionTimeoutMs;
        }

        /**
         * @param sessionTimeoutMs the session timeout in milliseconds
         * @since 1.0.0
         */
        public void setSessionTimeoutMs(int sessionTimeoutMs) {
            this.sessionTimeoutMs = sessionTimeoutMs;
        }

        /**
         * @return the connection timeout in milliseconds
         * @since 1.0.0
         */
        public int getConnectionTimeoutMs() {
            return connectionTimeoutMs;
        }

        /**
         * @param connectionTimeoutMs the connection timeout in milliseconds
         * @since 1.0.0
         */
        public void setConnectionTimeoutMs(int connectionTimeoutMs) {
            this.connectionTimeoutMs = connectionTimeoutMs;
        }
    }

    /** Settings used when {@code worker.id.type=consul}. */
    public static class Consul {
        /** Consul agent host. Default {@code 127.0.0.1}. */
        private String host = "127.0.0.1";
        /** Consul agent port. Default {@code 8500}. */
        private int port = 8500;
        /** KV base path for the allocation map. Default {@code workerid/workers}. */
        private String basePath = "workerid/workers";
        /** Renewal TTL (seconds); a slot not renewed within {@code 2 * ttl} is reclaimable. Default {@code 30}. */
        private int sessionTtlSeconds = 30;
        /** Optional ACL token for KV access (may be {@code null}). */
        private String aclToken;

        /**
         * @return the Consul agent host
         * @since 1.0.0
         */
        public String getHost() {
            return host;
        }

        /**
         * @param host the Consul agent host
         * @since 1.0.0
         */
        public void setHost(String host) {
            this.host = host;
        }

        /**
         * @return the Consul agent port
         * @since 1.0.0
         */
        public int getPort() {
            return port;
        }

        /**
         * @param port the Consul agent port
         * @since 1.0.0
         */
        public void setPort(int port) {
            this.port = port;
        }

        /**
         * @return the KV base path
         * @since 1.0.0
         */
        public String getBasePath() {
            return basePath;
        }

        /**
         * @param basePath the KV base path
         * @since 1.0.0
         */
        public void setBasePath(String basePath) {
            this.basePath = basePath;
        }

        /**
         * @return the renewal TTL in seconds
         * @since 1.0.0
         */
        public int getSessionTtlSeconds() {
            return sessionTtlSeconds;
        }

        /**
         * @param sessionTtlSeconds the renewal TTL in seconds
         * @since 1.0.0
         */
        public void setSessionTtlSeconds(int sessionTtlSeconds) {
            this.sessionTtlSeconds = sessionTtlSeconds;
        }

        /**
         * @return the optional ACL token
         * @since 1.0.0
         */
        public String getAclToken() {
            return aclToken;
        }

        /**
         * @param aclToken the optional ACL token
         * @since 1.0.0
         */
        public void setAclToken(String aclToken) {
            this.aclToken = aclToken;
        }
    }

    /** Settings used when {@code worker.id.type=nacos}. */
    public static class Nacos {
        /** Nacos server address. Default {@code 127.0.0.1:8848}. */
        private String serverAddr = "127.0.0.1:8848";
        /** Optional Nacos namespace id (may be {@code null}). */
        private String namespace;
        /** Config group holding the allocation map. Default {@code WORKERID}. */
        private String group = "WORKERID";
        /** Config dataId holding the allocation map. Default {@code workerid-allocations}. */
        private String dataId = "workerid-allocations";
        /** Optional auth username (may be {@code null}). */
        private String username;
        /** Optional auth password (may be {@code null}). */
        private String password;
        /** Renewal TTL (seconds); a slot not renewed within {@code 2 * ttl} is reclaimable. Default {@code 30}. */
        private long ttlSeconds = 30;

        /**
         * @return the Nacos server address
         * @since 1.0.0
         */
        public String getServerAddr() {
            return serverAddr;
        }

        /**
         * @param serverAddr the Nacos server address
         * @since 1.0.0
         */
        public void setServerAddr(String serverAddr) {
            this.serverAddr = serverAddr;
        }

        /**
         * @return the optional namespace id
         * @since 1.0.0
         */
        public String getNamespace() {
            return namespace;
        }

        /**
         * @param namespace the optional namespace id
         * @since 1.0.0
         */
        public void setNamespace(String namespace) {
            this.namespace = namespace;
        }

        /**
         * @return the config group
         * @since 1.0.0
         */
        public String getGroup() {
            return group;
        }

        /**
         * @param group the config group
         * @since 1.0.0
         */
        public void setGroup(String group) {
            this.group = group;
        }

        /**
         * @return the config dataId
         * @since 1.0.0
         */
        public String getDataId() {
            return dataId;
        }

        /**
         * @param dataId the config dataId
         * @since 1.0.0
         */
        public void setDataId(String dataId) {
            this.dataId = dataId;
        }

        /**
         * @return the optional auth username
         * @since 1.0.0
         */
        public String getUsername() {
            return username;
        }

        /**
         * @param username the optional auth username
         * @since 1.0.0
         */
        public void setUsername(String username) {
            this.username = username;
        }

        /**
         * @return the optional auth password
         * @since 1.0.0
         */
        public String getPassword() {
            return password;
        }

        /**
         * @param password the optional auth password
         * @since 1.0.0
         */
        public void setPassword(String password) {
            this.password = password;
        }

        /**
         * @return the renewal TTL in seconds
         * @since 1.0.0
         */
        public long getTtlSeconds() {
            return ttlSeconds;
        }

        /**
         * @param ttlSeconds the renewal TTL in seconds
         * @since 1.0.0
         */
        public void setTtlSeconds(long ttlSeconds) {
            this.ttlSeconds = ttlSeconds;
        }
    }

    /** Settings used when {@code worker.id.type=etcd}. */
    public static class Etcd {
        /** Comma-separated etcd endpoints. Default {@code http://127.0.0.1:2379}. */
        private String endpoints = "http://127.0.0.1:2379";
        /** Key prefix for the worker-id namespace. Default {@code /workerid/workers}. */
        private String basePath = "/workerid/workers";
        /** Lease TTL (seconds); the key is deleted when the lease expires. Default {@code 30}. */
        private long leaseTtlSeconds = 30;

        /**
         * @return the comma-separated etcd endpoints
         * @since 1.0.0
         */
        public String getEndpoints() {
            return endpoints;
        }

        /**
         * @param endpoints the comma-separated etcd endpoints
         * @since 1.0.0
         */
        public void setEndpoints(String endpoints) {
            this.endpoints = endpoints;
        }

        /**
         * @return the key prefix
         * @since 1.0.0
         */
        public String getBasePath() {
            return basePath;
        }

        /**
         * @param basePath the key prefix
         * @since 1.0.0
         */
        public void setBasePath(String basePath) {
            this.basePath = basePath;
        }

        /**
         * @return the lease TTL in seconds
         * @since 1.0.0
         */
        public long getLeaseTtlSeconds() {
            return leaseTtlSeconds;
        }

        /**
         * @param leaseTtlSeconds the lease TTL in seconds
         * @since 1.0.0
         */
        public void setLeaseTtlSeconds(long leaseTtlSeconds) {
            this.leaseTtlSeconds = leaseTtlSeconds;
        }
    }
}
