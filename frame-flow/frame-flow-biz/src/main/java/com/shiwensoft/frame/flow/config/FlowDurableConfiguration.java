package com.shiwensoft.frame.flow.config;

import com.shiwensoft.frame.flow.service.IFlowNoticeService;
import com.shiwensoft.frame.flow.support.listeners.FlowDurableEventListener;
import com.shiwensoft.frame.flow.support.listeners.FlowNoticeRemovalEvent;
import org.springframework.transaction.event.TransactionalEventListener;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.flowable.spring.boot.EngineConfigurationConfigurer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.ArrayList;
import java.util.Objects;
import org.flowable.common.engine.api.delegate.event.FlowableEventListener;

/** 引擎持久化监听和有限批次扫描，不依赖请求令牌。 */
@Configuration
@EnableScheduling
@RequiredArgsConstructor
@Slf4j
public class FlowDurableConfiguration {

	private final ObjectProvider<IFlowNoticeService> noticeService;

	/**
	 * 注册持久化监听器，保留引擎已配置的监听器。
	 * @return 引擎配置器
	 */
	@Bean
	public EngineConfigurationConfigurer<SpringProcessEngineConfiguration> durableEvents() {
		return engine -> {
			var listeners = new ArrayList<FlowableEventListener>();
			if (Objects.nonNull(engine.getEventListeners()))
				listeners.addAll(engine.getEventListeners());
			listeners.add(new FlowDurableEventListener(noticeService));
			engine.setEventListeners(listeners);
		};
	}

	/**
	 * 使用独立的两个调度线程，分别处理站内信投递和超时提醒，也不替换应用默认调度器。
	 * @return 本模块专用调度器
	 */
	@Bean(name = "flowDeliveryScheduler", defaultCandidate = false)
	public ThreadPoolTaskScheduler flowDeliveryScheduler() {
		var scheduler = new ThreadPoolTaskScheduler();
		scheduler.setPoolSize(2);
		scheduler.setThreadNamePrefix("flow-delivery-");
		return scheduler;
	}

	/** HTTP 节点通知独立限流；队列满时拒绝，不占用提醒线程或调用线程。 */
	@Bean(name = "flowNodeNotificationExecutor", defaultCandidate = false)
	public ThreadPoolTaskExecutor flowNodeNotificationExecutor() {
		var executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(2);
		executor.setMaxPoolSize(2);
		executor.setQueueCapacity(20);
		executor.setThreadNamePrefix("flow-node-notify-");
		executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
		return executor;
	}

	/** 独立扫描最多 100 条超时任务。 */
	@Scheduled(fixedDelayString = "${flow.delivery.scan-delay:60000}", scheduler = "flowDeliveryScheduler")
	public void scanReminders() {
		IFlowNoticeService service = noticeService.getObject();
		for (var row : service.listDueReminders()) {
			try {
				service.remind(row.getTenantId(), row.getTaskId());
			}
			catch (Exception exception) {
				log.warn("流程超时提醒暂未完成，任务 {}", row.getTaskId(), exception);
			}
		}
	}

	/** 投递流程通知到统一站内信；失败延迟一分钟再试，不阻塞引擎事务。 */
	@Scheduled(fixedDelayString = "${flow.delivery.scan-delay:60000}", scheduler = "flowDeliveryScheduler")
	public void scanNotices() {
		IFlowNoticeService service = noticeService.getObject();
		for (var row : service.listDueNotices()) {
			try {
				service.deliverNotice(row.getId());
			}
			catch (Exception exception) {
				service.delayNotice(row.getId());
				log.warn("流程站内信暂未发送，事件 {}", row.getId(), exception);
			}
		}
	}

	/**
	 * 引擎事务提交后立即撤销失效通知；事务回滚时不执行，避免丢失提醒。失败只记录日志，由扫描器重试。
	 * @param event 已置为 REMOVING 的通知事件
	 */
	@TransactionalEventListener(fallbackExecution = true)
	public void removeNoticesAfterCommit(FlowNoticeRemovalEvent event) {
		IFlowNoticeService service = noticeService.getObject();
		for (String id : event.noticeIds()) {
			try {
				service.deliverNotice(id);
			}
			catch (Exception exception) {
				// REMOVING 已随引擎事务提交，扫描器会再次尝试；不能把已成功的审批报告为失败。
				log.warn("流程站内信暂未删除，事件 {}", id, exception);
			}
		}
	}

}
