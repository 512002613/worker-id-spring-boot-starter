package com.liu.workerid.autoconfigure.redis;

import com.liu.workerid.autoconfigure.WorkerIdProperties;
import com.liu.workerid.core.WorkerIdAllocator;
import com.liu.workerid.core.WorkerIdAllocatorProvider;
import com.liu.workerid.core.WorkerIdAllocatorType;
import com.liu.workerid.support.redis.RedisWorkerIdAllocator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Registers the {@code redis} {@link WorkerIdAllocatorProvider}. Activated only when Spring
 * Data Redis' {@link StringRedisTemplate} is on the classpath. Contributes the provider
 * through this module's own {@code META-INF/spring.factories} (an {@code EnableAutoConfiguration}
 * entry), so auto-configuration must remain enabled for it to load.
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(StringRedisTemplate.class)
public class RedisWorkerIdAutoConfiguration {

    /**
     * @param redisTemplate the optional {@link StringRedisTemplate} bean
     * @return the provider that builds {@link RedisWorkerIdAllocator} for {@code type=redis}
     * @throws IllegalStateException if {@code type=redis} but no {@link StringRedisTemplate} exists
     * @since 1.0.0
     */
    @Bean
    public WorkerIdAllocatorProvider redisWorkerIdAllocatorProvider(
            ObjectProvider<StringRedisTemplate> redisTemplate) {
        return new WorkerIdAllocatorProvider() {
            @Override
            public String type() {
                return WorkerIdAllocatorType.REDIS.name();
            }

            @Override
            public WorkerIdAllocator create(WorkerIdProperties p, String instanceId) {
                StringRedisTemplate template = redisTemplate.getIfAvailable();
                if (template == null) {
                    throw new IllegalStateException(
                            "worker.id.type=redis but no StringRedisTemplate bean is present; "
                                    + "add spring-boot-starter-data-redis.");
                }
                return new RedisWorkerIdAllocator(instanceId, template, p.getRedis().getKeyPrefix(),
                        p.getRedis().getTtlSeconds(), p.getWorkerIdBits());
            }
        };
    }
}
