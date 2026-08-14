package com.liu.workerid.autoconfigure.nacos;

import com.alibaba.nacos.api.config.ConfigService;
import com.liu.workerid.autoconfigure.WorkerIdProperties;
import com.liu.workerid.core.WorkerIdAllocator;
import com.liu.workerid.core.WorkerIdAllocatorProvider;
import com.liu.workerid.core.WorkerIdAllocatorType;
import com.liu.workerid.support.nacos.NacosWorkerIdAllocator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the {@code nacos} {@link WorkerIdAllocatorProvider}. Activated only when Nacos'
 * {@link ConfigService} is on the classpath. Contributes the provider through this module's
 * own {@code META-INF/spring.factories} (an {@code EnableAutoConfiguration} entry), so
 * auto-configuration must remain enabled for it to load.
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(ConfigService.class)
public class NacosWorkerIdAutoConfiguration {

    /**
     * @return the provider that builds {@link NacosWorkerIdAllocator} for {@code type=nacos}
     * @since 1.0.0
     */
    @Bean
    public WorkerIdAllocatorProvider nacosWorkerIdAllocatorProvider() {
        return new WorkerIdAllocatorProvider() {
            @Override
            public String type() {
                return WorkerIdAllocatorType.NACOS.name();
            }

            @Override
            public WorkerIdAllocator create(WorkerIdProperties p, String instanceId) {
                WorkerIdProperties.Nacos n = p.getNacos();
                try {
                    return new NacosWorkerIdAllocator(instanceId, n.getServerAddr(), n.getNamespace(), n.getGroup(),
                            n.getDataId(), n.getUsername(), n.getPassword(),
                            n.getTtlSeconds(), p.getWorkerIdBits());
                } catch (Exception e) {
                    throw new IllegalStateException("failed to build Nacos worker id allocator", e);
                }
            }
        };
    }
}
