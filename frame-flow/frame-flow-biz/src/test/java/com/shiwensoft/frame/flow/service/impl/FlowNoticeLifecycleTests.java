package com.shiwensoft.frame.flow.service.impl;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.shiwensoft.frame.admin.api.dto.FlowMessageRemovalDTO;
import com.shiwensoft.frame.admin.api.feign.RemoteMessageService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.flow.entity.FlowNotice;
import com.shiwensoft.frame.flow.mapper.FlowNoticeMapper;
import com.shiwensoft.frame.flow.service.IProcessNodeDataService;
import com.shiwensoft.frame.flow.support.listeners.FlowNoticeRemovalEvent;
import org.apache.ibatis.mapping.Environment;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.flowable.engine.TaskService;
import org.flowable.task.api.TaskQuery;
import org.flowable.task.service.impl.persistence.entity.TaskEntity;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FlowNoticeLifecycleTests {

	private JdbcTemplate jdbc;
	private FlowNoticeServiceImpl service;
	private RemoteMessageService messages;
	private ApplicationEventPublisher events;
	private TransactionTemplate transaction;

	@BeforeEach
	void setUp() {
		var dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
		jdbc = new JdbcTemplate(dataSource);
		jdbc.execute("create table flow_notice(id varchar(64) primary key, tenant_id bigint, user_id varchar(64) not null, "
				+ "event_key varchar(255), kind varchar(32), title varchar(255), task_id varchar(64), "
				+ "instance_id varchar(64), created_at timestamp, status varchar(32), scheduled_at timestamp, "
				+ "sent_at timestamp, reminder_key varchar(64))");
		var configuration = new MybatisConfiguration();
		configuration.setMapUnderscoreToCamelCase(true);
		configuration.setEnvironment(new Environment("test", new SpringManagedTransactionFactory(), dataSource));
		GlobalConfigUtils.setGlobalConfig(configuration, new GlobalConfig()
				.setDbConfig(new GlobalConfig.DbConfig().setInsertStrategy(FieldStrategy.NOT_EMPTY)));
		configuration.addMapper(FlowNoticeMapper.class);
		var factory = new MybatisSqlSessionFactoryBuilder().build(configuration);
		messages = mock(RemoteMessageService.class);
		events = mock(ApplicationEventPublisher.class);
		var tasks = mock(TaskService.class);
		var query = mock(TaskQuery.class, RETURNS_SELF);
		when(tasks.createTaskQuery()).thenReturn(query);
		var nodes = mock(IProcessNodeDataService.class);
		when(nodes.getPublishedNode(any(), any())).thenReturn(R.ok());
		service = new FlowNoticeServiceImpl(null, null, nodes, tasks, messages, events);
		ReflectionTestUtils.setField(service, "baseMapper", new SqlSessionTemplate(factory).getMapper(FlowNoticeMapper.class));
		transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
		when(messages.removeFlowNotice(any())).thenReturn(R.ok(true));
	}

	@Test
	void pendingReminderPersistsEmptyRecipientWithNotEmptyGlobalStrategy() {
		var reminder = new FlowNotice();
		reminder.setId("pending-reminder");
		reminder.setUserId("");
		reminder.setStatus("PENDING");
		reminder.setKind("OVERDUE");
		assertThat(service.save(reminder)).isTrue();
		assertThat(jdbc.queryForObject("select user_id from flow_notice where id=?",
				String.class, reminder.getId())).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "ENTITY_DELETED", "TASK_COMPLETED", "TASK_ASSIGNED" })
	void endedOrTransferredTaskRemovesOnlyObsoleteNotices(String event) {
		insert("todo", 1, "task-A", "SENT", null);
		insert("urge", 1, "task-A", "SENT", null);
		insert("queued", 1, "task-A", "READY", null);
		insert("overdue", 1, "task-A", "PENDING", "task-A");
		insert("next-task", 1, "task-B", "SENT", null);
		insert("other-tenant", 2, "task-A", "SENT", null);
		insert("current-owner", 1, "task-A", "SENT", null);
		jdbc.update("update flow_notice set user_id='2002' where id='current-owner'");
		var task = mock(TaskEntity.class);
		when(task.getId()).thenReturn("task-A");
		when(task.getTenantId()).thenReturn("1");
		when(task.getProcessDefinitionId()).thenReturn("process-A");
		when(task.getTaskDefinitionKey()).thenReturn("node-A");
		when(task.getAssignee()).thenReturn("2002");
		transaction.executeWithoutResult(status -> service.record(task, event));
		verifyNoInteractions(messages);
		verify(events).publishEvent(any(FlowNoticeRemovalEvent.class));
		assertThat(state("overdue")).isEqualTo(event.equals("TASK_ASSIGNED") ? "PENDING" : "CANCELLED");
		for (String id : new String[] { "todo", "urge", "queued" }) {
			assertThat(state(id)).isEqualTo("REMOVING");
			transaction.executeWithoutResult(status -> service.deliverNotice(id));
			assertThat(state(id)).isEqualTo("CANCELLED");
		}
		verify(messages, times(3)).removeFlowNotice(argThat(removal ->
				removal.getTaskId().equals("task-A") && removal.getUserId().equals(1001L)
						&& removal.getRequestKey().startsWith("flow:")));
		verify(messages, never()).sendNotice(any());
		if (event.equals("TASK_ASSIGNED")) {
			assertThat(state("current-owner")).isEqualTo("SENT");
		}
		else {
			assertThat(state("current-owner")).isEqualTo("REMOVING");
			transaction.executeWithoutResult(status -> service.deliverNotice("current-owner"));
			assertThat(state("current-owner")).isEqualTo("CANCELLED");
		}
		assertThat(state("next-task")).isEqualTo("SENT");
		assertThat(state("other-tenant")).isEqualTo("SENT");
	}

	@Test
	void failedRemovalCanRetryAndAnEndedTaskIsNeverDeliveredAgain() {
		// READY 可能是发送成功但响应丢失的重试；即使任务已结束也要尝试清理原消息。
		insert("queued", 1, "task-A", "READY", null);
		when(messages.removeFlowNotice(any())).thenReturn(R.failed("暂时不可用"));
		assertThatThrownBy(() -> transaction.executeWithoutResult(status -> service.deliverNotice("queued")))
				.isInstanceOf(IllegalStateException.class);
		assertThat(state("queued")).isEqualTo("READY");
		when(messages.removeFlowNotice(any())).thenReturn(R.ok(true));
		transaction.executeWithoutResult(status -> service.deliverNotice("queued"));
		assertThat(state("queued")).isEqualTo("CANCELLED");
		verify(messages, never()).sendNotice(any());
		verify(messages, times(2)).removeFlowNotice(any(FlowMessageRemovalDTO.class));
	}

	private void insert(String id, long tenant, String task, String status, String reminder) {
		jdbc.update("insert into flow_notice(id,tenant_id,user_id,task_id,status,reminder_key,scheduled_at) values(?,?,?,?,?,?,CURRENT_TIMESTAMP)",
				id, tenant, "1001", task, status, reminder);
	}

	private String state(String id) {
		return jdbc.queryForObject("select status from flow_notice where id=?", String.class, id);
	}
}
