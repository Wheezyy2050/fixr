package io.reflectoring.demo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * Small bounded pool for advisory verification pre-checks. Uploads return
 * immediately; the worker only ever writes verification_checks rows.
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    public static final String VERIFICATION_PRECHECK_EXECUTOR = "verificationPreCheckExecutor";

    @Bean(name = VERIFICATION_PRECHECK_EXECUTOR)
    public Executor verificationPreCheckExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("verification-precheck-");
        /* Saturation must not silently leave a QUEUED row forever. */
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}
