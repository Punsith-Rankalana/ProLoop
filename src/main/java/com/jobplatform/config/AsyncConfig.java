package com.jobplatform.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * Small bounded pool for reading CVs and refreshing analyses in the background. If the queue is full the work is not
 * lost: it stays PENDING in the database and the periodic sweeper picks it up.
 */
@Configuration
@EnableScheduling
public class AsyncConfig {

    @Bean("cvTaskExecutor")
    public ThreadPoolTaskExecutor cvTaskExecutor() {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setCorePoolSize(2);
        ex.setMaxPoolSize(4);
        ex.setQueueCapacity(200);
        ex.setThreadNamePrefix("cv-");
        ex.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy());
        ex.setWaitForTasksToCompleteOnShutdown(false);
        return ex;
    }
}
