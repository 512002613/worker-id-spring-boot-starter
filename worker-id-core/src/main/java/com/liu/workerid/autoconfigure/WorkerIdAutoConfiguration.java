package com.liu.workerid.autoconfigure;

import com.liu.workerid.core.AllocateException;
import com.liu.workerid.core.WorkerIdAllocator;
import com.liu.workerid.core.WorkerIdAllocatorProvider;
import com.liu.workerid.core.WorkerIdAllocatorType;
import com.liu.workerid.core.WorkerIdChangeListener;
import com.liu.workerid.core.WorkerIdHolder;
import com.liu.workerid.core.WorkerIdLogger;
import com.liu.workerid.support.LocalWorkerIdAllocator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.lang.management.ManagementFactory;
import java.net.InetAddress;
import java.util.List;

/**
 * Central auto-configuration. It:
 * <ol>
 *   <li>collects every {@link WorkerIdAllocatorProvider} bean (core provides local,
 *       each backend module contributes its own),</li>
 *   <li>selects the one matching {@link WorkerIdProperties#getType()},</li>
 *   <li>builds the {@link WorkerIdAllocator}, {@link WorkerIdHolder}, and the renewal
 *       scheduler. The {@link com.liu.workerid.core.WorkerId} static facade
 *       is kept in sync by the holder.</li>
 * </ol>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(WorkerIdProperties.class)
public class WorkerIdAutoConfiguration {

    /**
     * Provides the {@code local} backend (fixed worker id from configuration). Always present
     * so {@code worker.id.type=local} works even with no other module on the classpath.
     *
     * @return the local allocator provider
     * @since 1.0.0
     */
    @Bean
    @ConditionalOnMissingBean
    public WorkerIdAllocatorProvider localWorkerIdAllocatorProvider() {
        return new WorkerIdAllocatorProvider() {
            @Override
            public String type() {
                return WorkerIdAllocatorType.LOCAL.name();
            }

            @Override
            public WorkerIdAllocator create(WorkerIdProperties p, String instanceId) {
                return new LocalWorkerIdAllocator(p.getLocal().getWorkerId(), p.getWorkerIdBits());
            }
        };
    }

    /**
     * Selects the provider matching {@link WorkerIdProperties#getType()} and builds the
     * active {@link WorkerIdAllocator}. Registered with {@code destroyMethod="release"} so
     * Spring calls {@link WorkerIdAllocator#release()} on shutdown.
     *
     * @param properties the worker-id configuration
     * @param providers  all {@link WorkerIdAllocatorProvider} beans (core + backend modules)
     * @return the configured allocator
     * @since 1.0.0
     */
    @Bean(destroyMethod = "release")
    @ConditionalOnMissingBean
    public WorkerIdAllocator workerIdAllocator(WorkerIdProperties properties,
                                               ObjectProvider<List<WorkerIdAllocatorProvider>> providers) {
        List<WorkerIdAllocatorProvider> list = providers.getIfAvailable();
        if (list == null || list.isEmpty()) {
            throw new IllegalStateException(
                    "No WorkerIdAllocatorProvider found. Did you include a worker-id-* module "
                            + "or keep the default type=local?");
        }
        String wanted = properties.getType() == null ? "" : properties.getType().trim();
        WorkerIdAllocatorProvider provider = list.stream()
                .filter(p -> p.type().equalsIgnoreCase(wanted))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "No WorkerIdAllocatorProvider matches type=" + properties.getType()
                                + ". Available providers: " + list
                                + ". Make sure the matching worker-id-* module is on the classpath."));
        return provider.create(properties, resolveInstanceId(properties));
    }

    /**
     * Builds the {@link WorkerIdHolder}, auto-registers every {@link WorkerIdChangeListener}
     * bean, and performs the initial allocation (fail-soft: a registry outage at boot does not
     * crash the application; the background scheduler keeps retrying). Registered with
     * {@code destroyMethod="close"} so the static facade is unbound on shutdown.
     *
     * @param properties the worker-id configuration
     * @param allocator  the active allocator
     * @param listeners  all {@link WorkerIdChangeListener} beans (may be empty)
     * @return the holder
     * @since 1.0.0
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    public WorkerIdHolder workerIdHolder(WorkerIdProperties properties, WorkerIdAllocator allocator,
                                         ObjectProvider<List<WorkerIdChangeListener>> listeners) {
        String instanceId = resolveInstanceId(properties);
        WorkerIdHolder holder = new WorkerIdHolder(instanceId);
        List<WorkerIdChangeListener> l = listeners.getIfAvailable();
        if (l != null) {
            l.forEach(holder::addListener);
        }
        try {
            holder.setWorkerId(allocator.allocate());
        } catch (AllocateException e) {
            // Fail-soft: do not crash the whole application at boot if the registry is
            // unreachable. The background scheduler keeps retrying allocation; WorkerId.current()
            // simply throws until a worker id is successfully allocated.
            WorkerIdLogger.warn("failed to allocate worker id for instance " + instanceId
                    + " at startup; will keep retrying in the background.", e);
        }
        return holder;
    }

    /**
     * Builds the background renewal / keep-alive scheduler.
     *
     * @param holder     the worker-id holder
     * @param allocator  the active allocator
     * @param properties the worker-id configuration
     * @return the renewal scheduler
     * @since 1.0.0
     */
    @Bean
    @ConditionalOnMissingBean
    public WorkerIdRenewScheduler workerIdRenewScheduler(WorkerIdHolder holder, WorkerIdAllocator allocator,
                                                         WorkerIdProperties properties) {
        return new WorkerIdRenewScheduler(holder, allocator, properties);
    }

    /**
     * Resolves the stable instance id: the explicit {@code worker.id.instance-id} when set,
     * otherwise {@code <hostname>-<pid>}, falling back to a nano-time-based id if the
     * hostname cannot be determined.
     *
     * @param properties the worker-id configuration
     * @return the resolved instance id
     * @since 1.0.0
     */
    static String resolveInstanceId(WorkerIdProperties properties) {
        if (properties.getInstanceId() != null && !properties.getInstanceId().trim().isEmpty()) {
            return properties.getInstanceId().trim();
        }
        try {
            String host = InetAddress.getLocalHost().getHostName();
            String pid = ManagementFactory.getRuntimeMXBean().getName().split("@")[0];
            return host + "-" + pid;
        } catch (Exception e) {
            return "instance-" + System.nanoTime();
        }
    }
}
