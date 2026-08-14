package com.liu.workerid.autoconfigure.consul;

import com.liu.workerid.autoconfigure.WorkerIdProperties;
import com.liu.workerid.core.WorkerIdAllocator;
import com.liu.workerid.core.WorkerIdAllocatorProvider;
import com.liu.workerid.core.WorkerIdAllocatorType;
import com.liu.workerid.support.consul.ConsulWorkerIdAllocator;
import com.ecwid.consul.v1.ConsulClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the {@code consul} {@link WorkerIdAllocatorProvider}. Activated only when
 * {@code consul-api}'s {@link ConsulClient} is on the classpath. Contributes the provider
 * through this module's own {@code META-INF/spring.factories} (an {@code EnableAutoConfiguration}
 * entry), so auto-configuration must remain enabled for it to load.
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(ConsulClient.class)
public class ConsulWorkerIdAutoConfiguration {

    /**
     * @return the provider that builds {@link ConsulWorkerIdAllocator} for {@code type=consul}
     * @since 1.0.0
     */
    @Bean
    public WorkerIdAllocatorProvider consulWorkerIdAllocatorProvider() {
        return new WorkerIdAllocatorProvider() {
            @Override
            public String type() {
                return WorkerIdAllocatorType.CONSUL.name();
            }

            @Override
            public WorkerIdAllocator create(WorkerIdProperties p, String instanceId) {
                WorkerIdProperties.Consul c = p.getConsul();
                return new ConsulWorkerIdAllocator(instanceId, c.getHost(), c.getPort(), c.getBasePath(),
                        c.getAclToken(), c.getSessionTtlSeconds(), p.getWorkerIdBits());
            }
        };
    }
}
