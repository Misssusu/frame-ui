package com.shiwensoft.frame.aigc.config;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * AI校对任务线程池配置
 * <p>
 * 用于配置校对任务的并发执行线程池，支持分批并发调用AI服务以提升处理效率。
 * 线程池大小默认为3，与AI服务的并发调用限制对齐。
 * </p>
 *
 * @author pig
 * @date 2025-12-27
 */
@Slf4j
@Data
@Configuration
@ConfigurationProperties(prefix = "pig.ai.proofread.async")
public class ProofreadThreadPoolConfig {

	/**
	 * 核心线程数（与AI服务并发限制对齐）
	 */
	private int corePoolSize = 3;

	/**
	 * 最大线程数（固定大小，避免超出AI限制）
	 */
	private int maxPoolSize = 3;

	/**
	 * 队列容量
	 */
	private int queueCapacity = 100;

	/**
	 * 线程名称前缀
	 */
	private String threadNamePrefix = "proofread-";

	/**
	 * 线程空闲时间(秒)
	 */
	private int keepAliveSeconds = 60;

	/**
	 * 批次大小 - 每批次并发处理的维度数量
	 */
	private int batchSize = 3;

	/**
	 * 创建校对任务专用线程池
	 */
	@Bean("proofreadTaskExecutor")
	public Executor proofreadTaskExecutor() {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

		// 核心线程数
		executor.setCorePoolSize(corePoolSize);

		// 最大线程数
		executor.setMaxPoolSize(maxPoolSize);

		// 队列容量
		executor.setQueueCapacity(queueCapacity);

		// 线程名称前缀
		executor.setThreadNamePrefix(threadNamePrefix);

		// 线程空闲时间
		executor.setKeepAliveSeconds(keepAliveSeconds);

		// 拒绝策略: 由调用线程处理，避免任务丢失
		executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());

		// 等待所有任务完成后关闭线程池
		executor.setWaitForTasksToCompleteOnShutdown(true);

		// 等待终止时间
		executor.setAwaitTerminationSeconds(60);

		// 初始化
		executor.initialize();

		log.info("初始化校对任务线程池: corePoolSize={}, maxPoolSize={}, queueCapacity={}, batchSize={}",
				corePoolSize, maxPoolSize, queueCapacity, batchSize);

		return executor;
	}

}
