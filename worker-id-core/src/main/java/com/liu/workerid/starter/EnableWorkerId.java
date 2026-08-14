package com.liu.workerid.starter;

import com.liu.workerid.autoconfigure.WorkerIdAutoConfiguration;
import org.springframework.context.annotation.Import;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Opt-in switch for the worker id starter.
 *
 * <p>Normally the starter activates automatically through {@code META-INF/spring.factories}
 * (the core {@link WorkerIdAutoConfiguration} is registered as an {@code EnableAutoConfiguration}).
 * This annotation re-imports that core configuration explicitly, which is handy when you have
 * disabled Spring Boot auto-configuration.</p>
 *
 * <p><strong>Important:</strong> each backend module (consul / redis / nacos / zookeeper / etcd)
 * contributes its {@code WorkerIdAllocatorProvider} through its <em>own</em>
 * {@code META-INF/spring.factories} {@code EnableAutoConfiguration} entry. If you turn off
 * auto-configuration globally (e.g. {@code spring.autoconfigure.enabled=false}), those provider
 * beans will NOT be registered — so only {@code type=local} works, and a non-local
 * {@code worker.id.type} will fail to find a matching provider. For non-local backends you must
 * therefore keep auto-configuration enabled (or explicitly enable each backend's auto-config).</p>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import(WorkerIdAutoConfiguration.class)
public @interface EnableWorkerId {
}
