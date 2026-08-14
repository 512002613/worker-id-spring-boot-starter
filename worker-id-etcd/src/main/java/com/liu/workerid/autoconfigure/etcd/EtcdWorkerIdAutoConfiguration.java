package com.liu.workerid.autoconfigure.etcd;

import com.liu.workerid.autoconfigure.WorkerIdProperties;
import com.liu.workerid.core.WorkerIdAllocator;
import com.liu.workerid.core.WorkerIdAllocatorProvider;
import com.liu.workerid.core.WorkerIdAllocatorType;
import com.liu.workerid.support.etcd.EtcdWorkerIdAllocator;
import io.etcd.jetcd.Client;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the {@code etcd} {@link WorkerIdAllocatorProvider}. Activated only when jetcd's
 * {@link Client} is on the classpath. Contributes the provider through this module's own
 * {@code META-INF/spring.factories} (an {@code EnableAutoConfiguration} entry), so
 * auto-configuration must remain enabled for it to load.
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(Client.class)
public class EtcdWorkerIdAutoConfiguration {

    /**
     * @return the provider that builds {@link EtcdWorkerIdAllocator} for {@code type=etcd}
     * @since 1.0.0
     */
    @Bean
    public WorkerIdAllocatorProvider etcdWorkerIdAllocatorProvider() {
        return new WorkerIdAllocatorProvider() {
            @Override
            public String type() {
                return WorkerIdAllocatorType.ETCD.name();
            }

            @Override
            public WorkerIdAllocator create(WorkerIdProperties p, String instanceId) {
                WorkerIdProperties.Etcd e = p.getEtcd();
                return new EtcdWorkerIdAllocator(e.getEndpoints(), e.getBasePath(),
                        e.getLeaseTtlSeconds(), p.getWorkerIdBits());
            }
        };
    }
}
