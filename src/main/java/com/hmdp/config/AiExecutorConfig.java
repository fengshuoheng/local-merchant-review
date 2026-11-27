package com.hmdp.config;

import cn.hutool.core.thread.ThreadFactoryBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * AI 调用相关线程池与并发控制。
 *
 * 流式请求在独立线程中执行，不占用 Tomcat 工作线程；线程池容量、队列长度、
 * 同时进行的模型调用数都可配置，过载时直接拒绝而不是无限堆积。
 */
@Configuration
public class AiExecutorConfig {

    @Value("${ai.summary.concurrency:4}")
    private int concurrency;

    @Value("${ai.summary.queue-capacity:8}")
    private int queueCapacity;

    @Bean(destroyMethod = "shutdown")
    public ThreadPoolExecutor aiStreamExecutor() {
        return new ThreadPoolExecutor(
                concurrency,
                concurrency,
                0L,
                TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(queueCapacity),
                new ThreadFactoryBuilder().setNamePrefix("ai-stream-").setDaemon(true).build(),
                new ThreadPoolExecutor.AbortPolicy());
    }

    @Bean
    public Semaphore aiRequestSemaphore() {
        return new Semaphore(concurrency, true);
    }
}
