package com.shiwensoft.frame.flow.support.listeners;

import com.shiwensoft.frame.flow.event.FlowStatusEventPublisher;
import com.shiwensoft.frame.flow.config.FlowDurableConfiguration;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;
import java.util.concurrent.CountDownLatch;
import com.shiwensoft.frame.flow.mapper.ProcessInstanceRecordMapper;
import com.sun.net.httpserver.HttpServer;
import org.flowable.task.service.impl.persistence.entity.TaskEntity;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NodeTaskCompleteNotifyTests {

	@Test
	void sendsOnlyAfterCommit() throws Exception {
		verifyDelivery(200);
	}

	@Test
	void failedRequestDoesNotEscapeOrRetry() throws Exception {
		verifyDelivery(500);
	}

	@Test
	void saturatedExecutorDropsNotificationWithoutBlockingOrRetry() throws Exception {
		var executor = new FlowDurableConfiguration(null).flowNodeNotificationExecutor();
		executor.initialize();
		var release = new CountDownLatch(1);
		var started = new CountDownLatch(2);
		var logs = new ListAppender<ILoggingEvent>();
		logs.start();
		Logger logger = (Logger) LoggerFactory.getLogger(NodeTaskCompleteNotify.class);
		logger.addAppender(logs);
		try {
			for (int i = 0; i < 2; i++) {
				executor.execute(() -> {
					started.countDown();
					try {
						release.await();
					}
					catch (InterruptedException exception) {
						Thread.currentThread().interrupt();
					}
				});
			}
			assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
			for (int i = 0; i < 20; i++)
				executor.execute(() -> { });
			TaskEntity task = mock(TaskEntity.class);
			when(task.getId()).thenReturn("rejected-task");
			when(task.getProcessInstanceId()).thenReturn("rejected-instance");
			NodeTaskCompleteNotify notifier = new NodeTaskCompleteNotify(mock(ProcessInstanceRecordMapper.class),
					mock(FlowStatusEventPublisher.class), executor);
			assertThatCode(() -> notifier.notifyTaskCompleted(task, "http://127.0.0.1:1/rejected"))
				.doesNotThrowAnyException();
			assertThat(executor.getPoolSize()).isEqualTo(2);
			assertThat(executor.getThreadPoolExecutor().getQueue()).hasSize(20);
			assertThat(logs.list).hasSize(1);
			assertThat(logs.list.get(0).getFormattedMessage())
				.contains("节点完成通知未提交", "rejected-task", "rejected-instance", "TaskRejectedException")
				.doesNotContain("http://");
			release.countDown();
			executor.getThreadPoolExecutor().shutdown();
			assertThat(executor.getThreadPoolExecutor().awaitTermination(5, TimeUnit.SECONDS)).isTrue();
			assertThat(executor.getThreadPoolExecutor().getCompletedTaskCount()).isEqualTo(22);
		}
		finally {
			release.countDown();
			executor.shutdown();
			logger.detachAppender(logs);
			logs.stop();
		}
	}

	private void verifyDelivery(int status) throws Exception {
		var requests = new LinkedBlockingQueue<String>();
		var executor = new FlowDurableConfiguration(null).flowNodeNotificationExecutor();
		executor.initialize();
		var logs = new ListAppender<ILoggingEvent>();
		logs.start();
		Logger logger = (Logger) LoggerFactory.getLogger(NodeTaskCompleteNotify.class);
		logger.addAppender(logs);
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/callback", exchange -> {
			try (exchange) {
				String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
				exchange.sendResponseHeaders(status, -1);
				requests.add(body);
			}
		});
		server.start();
		TransactionSynchronizationManager.initSynchronization();
		try {
			TaskEntity task = mock(TaskEntity.class);
			when(task.getProcessDefinitionId()).thenReturn("flow1:1:definition1");
			when(task.getId()).thenReturn("task1");
			when(task.getProcessInstanceId()).thenReturn("instance1");
			NodeTaskCompleteNotify notifier = new NodeTaskCompleteNotify(mock(ProcessInstanceRecordMapper.class),
					mock(FlowStatusEventPublisher.class), executor);
			notifier.notifyTaskCompleted(task, "http://127.0.0.1:" + server.getAddress().getPort() + "/callback");
			assertThat(requests.poll(200, TimeUnit.MILLISECONDS)).isNull();
			var synchronizations = TransactionSynchronizationManager.getSynchronizations();
			assertThatCode(() -> synchronizations.forEach(sync -> sync.afterCommit())).doesNotThrowAnyException();
			assertThat(requests.poll(5, TimeUnit.SECONDS)).contains("\"taskId\":\"task1\"", "\"taskType\":\"COMPLETE\"");
			assertThat(requests.poll(200, TimeUnit.MILLISECONDS)).isNull();
			executor.getThreadPoolExecutor().shutdown();
			assertThat(executor.getThreadPoolExecutor().awaitTermination(5, TimeUnit.SECONDS)).isTrue();
			if (status == 500) {
				assertThat(logs.list).hasSize(1);
				assertThat(logs.list.get(0).getFormattedMessage())
					.contains("任务 task1", "实例 instance1", "HTTP 500").doesNotContain("http://", "taskType");
			}
		}
		finally {
			TransactionSynchronizationManager.clearSynchronization();
			server.stop(0);
			executor.shutdown();
			logger.detachAppender(logs);
			logs.stop();
		}
	}

}
