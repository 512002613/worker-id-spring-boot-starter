package com.liu.workerid.sample;

import com.liu.workerid.starter.EnableWorkerId;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Sample Spring Boot application demonstrating the worker-id starter.
 *
 * <p>With {@link EnableWorkerId} (or simply by having a {@code worker-id-*} module on the
 * classpath) the starter auto-configures, and {@link com.liu.workerid.core.WorkerId#current()}
 * becomes available from anywhere without injection.</p>
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
@EnableWorkerId
@SpringBootApplication
public class DemoApplication {

    /**
     * Application entry point.
     *
     * @param args command-line arguments
     * @since 1.0.0
     */
    public static void main(String[] args) {
        SpringApplication.run(DemoApplication.class, args);
    }
}

