package com.liu.workerid.autoconfigure.zookeeper;

import com.liu.workerid.autoconfigure.WorkerIdProperties;
import com.liu.workerid.core.WorkerIdAllocator;
import com.liu.workerid.core.WorkerIdAllocatorProvider;
import com.liu.workerid.core.WorkerIdAllocatorType;
import com.liu.workerid.support.zookeeper.ZookeeperWorkerIdAllocator;
import org.apache.curator.framework.CuratorFramework;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the {@code zookeeper} {@link WorkerIdAllocatorProvider}. Activated only when
 * Curator's {@link CuratorFramework} is on the classpath. Contributes the provider through
 * this module's own {@code META-INF/spring.factories} (an {@code EnableAutoConfiguration}
 * entry), so auto-configuration must remain enabled for it to load.
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(CuratorFramework.class)
public class ZookeeperWorkerIdAutoConfiguration {

    /**
     * @return the provider that builds {@link ZookeeperWorkerIdAllocator} for {@code type=zookeeper}
     * @since 1.0.0
     */
    @Bean
    public WorkerIdAllocatorProvider zookeeperWorkerIdAllocatorProvider() {
        return new WorkerIdAllocatorProvider() {
            @Override
            public String type() {
                return WorkerIdAllocatorType.ZOOKEEPER.name();
            }

            @Override
            public WorkerIdAllocator create(WorkerIdProperties p, String instanceId) {
                WorkerIdProperties.Zookeeper z = p.getZookeeper();
                return new ZookeeperWorkerIdAllocator(z.getConnectString(), z.getBasePath(),
                        z.getSessionTimeoutMs(), z.getConnectionTimeoutMs(), p.getWorkerIdBits());
            }
        };
    }
}
