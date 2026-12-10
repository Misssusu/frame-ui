package com.shiwensoft.frame.common.job.service;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.serializer.JacksonSerializer;
import com.github.kagkarlsson.scheduler.serializer.JavaSerializer;
import com.github.kagkarlsson.scheduler.task.Execution;
import com.github.kagkarlsson.scheduler.task.ExecutionComplete;
import com.github.kagkarlsson.scheduler.task.ExecutionContext;
import com.github.kagkarlsson.scheduler.task.ExecutionOperations;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.tenant.FrameTenantConfigProperties;
import com.shiwensoft.frame.common.data.tenant.FrameTenantHandler;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import com.shiwensoft.frame.common.job.DbJobAutoConfiguration;
import com.shiwensoft.frame.common.job.annotation.FrameJobHandler;
import com.shiwensoft.frame.common.job.handler.JobHandlerRegistry;
import com.shiwensoft.frame.common.job.mapper.JobLogMapper;
import com.shiwensoft.frame.common.job.model.JobDefinition;
import com.shiwensoft.frame.common.job.model.JobRequest;
import com.shiwensoft.frame.common.job.model.JobView;
import com.shiwensoft.frame.common.job.properties.JobProperties;
import org.h2.jdbcx.JdbcDataSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobServiceTests {

	private JdbcDataSource source;

	private JdbcTemplate jdbc;

	private JobService jobs;

	@BeforeEach
	void setup() {
		source = new JdbcDataSource();
		source.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000");
		jdbc = new JdbcTemplate(source);
		jdbc.execute("""
				CREATE TABLE scheduled_tasks (task_name VARCHAR, task_instance VARCHAR, task_data BLOB,
				execution_time TIMESTAMP, picked BOOLEAN, picked_by VARCHAR, last_success TIMESTAMP,
				last_failure TIMESTAMP, consecutive_failures INT, last_heartbeat TIMESTAMP, version BIGINT,
				PRIMARY KEY(task_name,task_instance))
				""");
		jdbc.execute("""
				CREATE TABLE frame_job_log (id VARCHAR, service_name VARCHAR, tenant_id BIGINT, job_id VARCHAR,
				job_name VARCHAR, handler VARCHAR, parameters VARCHAR, trigger_type VARCHAR, status VARCHAR,
				node VARCHAR, scheduled_at BIGINT, started_at BIGINT, finished_at BIGINT, duration_ms BIGINT,
				messages VARCHAR, exception VARCHAR, result_json VARCHAR)
				""");
		var logs = mock(JobLogStore.class);
		when(logs.serviceName()).thenReturn("worker");
		var handlers = new JobHandlerRegistry();
		var beans = new DefaultListableBeanFactory();
		beans.registerSingleton("handlers", new Handlers());
		handlers.initialize(beans);
		var properties = new JobProperties();
		properties.setTableName("scheduled_tasks");
		var config = new DbJobAutoConfiguration();
		var task = config.frameJobTask(mock(JobExecutor.class));
		var scheduler = config.frameJobScheduler(source, task, properties, logs);
		jobs = config.jobService(logs, handlers, scheduler, task, source, properties);
	}

	/** 早期版本以 Java 序列化写入 task_data，升级后仍须能读取。 */
	private void legacy(String id, Long tenant, String handler) {
		var job = new JobDefinition(id, "worker", tenant, "Task_% " + id, handler, null, "0 * * * * *", "UTC",
				true, false, 1L);
		jdbc.update("INSERT INTO scheduled_tasks (task_name,task_instance,task_data,execution_time,picked,version)"
				+ " VALUES (?,?,?,CURRENT_TIMESTAMP,FALSE,1)", JobExecutor.TASK_NAME, id,
				new JavaSerializer().serialize(job));
	}

	@Test
	void filtersByTenantAndHidesManagedHandlersBeforePagination() {
		legacy("a", 2L, "generic");
		legacy("b", 1L, "managed");
		legacy("c", 1L, "generic");
		legacy("d", 1L, "generic");
		var page = jobs.page(1L, "_%", true, 2, 1);
		assertEquals(2, page.total());
		assertEquals(List.of("d"), page.records().stream().map(JobView::id).toList());
		assertEquals(List.of("b"), jobs.page(1L, "", null, 1, 10, "managed").records().stream().map(JobView::id).toList());
	}

	@Test
	void tenantCannotSeeOrChangeOtherTenantTasks() {
		legacy("other", 2L, "generic");
		assertThrows(IllegalArgumentException.class, () -> jobs.get(1L, "other"));
		assertThrows(IllegalArgumentException.class, () -> jobs.pause(1L, "other"));
	}

	@Test
	void writesJavaForOldNodesAndReadsJsonAndRejectsChangesWhileRunning() {
		var request = new JobRequest("demo", "generic", "{}", "0 * * * * *", "UTC");
		String id = jobs.create(1L, request).id();
		byte[] data = jdbc.queryForObject("SELECT task_data FROM scheduled_tasks WHERE task_instance=?", byte[].class, id);
		// Java 序列化流以 0xACED 开头，滚动升级期间旧节点仍能读取。
		assertEquals((byte) 0xAC, data[0]);
		assertEquals((byte) 0xED, data[1]);
		var json = new JobDefinition("json", "worker", 1L, "json", "generic", null, "0 * * * * *", "UTC", false, false,
				1L);
		jdbc.update("INSERT INTO scheduled_tasks (task_name,task_instance,task_data,execution_time,picked,version)"
				+ " VALUES (?,?,?,CURRENT_TIMESTAMP,FALSE,1)", JobExecutor.TASK_NAME, "json",
				new JacksonSerializer().serialize(json));
		assertEquals("json", jobs.get(1L, "json").name());

		jobs.enable(1L, id);
		jdbc.update("UPDATE scheduled_tasks SET picked=TRUE WHERE task_instance=?", id);
		assertTrue(jobs.get(1L, id).running());
		assertThrows(IllegalStateException.class, () -> jobs.pause(1L, id));
		assertThrows(IllegalStateException.class, () -> jobs.update(1L, id, request));
		assertThrows(IllegalStateException.class, () -> jobs.delete(1L, id));
		assertThrows(IllegalStateException.class, () -> jobs.runNow(1L, id));

		jdbc.update("UPDATE scheduled_tasks SET picked=FALSE WHERE task_instance=?", id);
		jobs.pause(1L, id);
		assertFalse(jobs.get(1L, id).enabled());
		assertNull(jobs.get(1L, id).nextExecution());
	}

	@Test
	void writeWaitsForRowLockHeldByCallerTransaction() throws Exception {
		String id = jobs.create(1L, new JobRequest("demo", "generic", "{}", "0 * * * * *", "UTC")).id();
		var transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
		var threads = Executors.newFixedThreadPool(2);
		var locked = new CountDownLatch(1);
		var release = new CountDownLatch(1);
		try {
			var holder = threads.submit(() -> transaction.executeWithoutResult(status -> {
				jobs.lockView(1L, id);
				locked.countDown();
				try {
					release.await(5, TimeUnit.SECONDS);
				}
				catch (InterruptedException ex) {
					Thread.currentThread().interrupt();
				}
				jobs.update(1L, id, new JobRequest("renamed", "generic", "{}", "0 * * * * *", "UTC"));
			}));
			assertTrue(locked.await(5, TimeUnit.SECONDS));
			var enabling = threads.submit(() -> jobs.enable(1L, id));
			Thread.sleep(300);
			assertFalse(enabling.isDone(), "持锁事务提交前，其他写操作必须等待");
			release.countDown();
			holder.get(5, TimeUnit.SECONDS);
			enabling.get(5, TimeUnit.SECONDS);
			JobView view = jobs.get(1L, id);
			assertEquals("renamed", view.name());
			assertTrue(view.enabled());
		}
		finally {
			release.countDown();
			threads.shutdownNow();
		}
		assertThrows(IllegalStateException.class, () -> jobs.lockView(1L, id));
	}

	@Test
	void legacySystemLogsFinishAndManagedLogsStayHidden() throws Exception {
		var factory = new MybatisSqlSessionFactoryBean();
		factory.setDataSource(source);
		var configuration = new MybatisConfiguration();
		configuration.addMapper(JobLogMapper.class);
		factory.setConfiguration(configuration);
		var plugins = new MybatisPlusInterceptor();
		plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new FrameTenantHandler(new FrameTenantConfigProperties())));
		plugins.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));
		factory.setPlugins(plugins);
		var store = new JobLogStore(new SqlSessionTemplate(factory.getObject()).getMapper(JobLogMapper.class), "worker");

		var system = new JobDefinition("system", "worker", null, "系统任务", "generic", null, "0 * * * * *", "UTC",
				true, false, 1L);
		String systemLog = store.startLog(system, "node", 1L);
		store.finishLog(system, systemLog, "SUCCESS", null, null, null);
		assertEquals("SUCCESS",
				jdbc.queryForObject("SELECT status FROM frame_job_log WHERE id=?", String.class, systemLog));

		var managed = new JobDefinition("managed", "worker", 1L, "托管任务", "managed", null, "0 * * * * *", "UTC",
				true, false, 1L);
		String managedLog = store.startLog(managed, "node", 1L);
		store.finishLog(managed, managedLog, "SUCCESS", null, null, null);
		TenantBroker.runAs(1L, tenant -> {
			assertEquals(0, store.logs("", "", "", 1, 10, List.of("managed")).total());
			assertThrows(IllegalArgumentException.class, () -> store.deleteLog(managedLog, List.of("managed")));
		});

		// 租户插件按上下文隔离：租户 2 看不到、也删不掉租户 1 的日志。
		var generic = new JobDefinition("generic", "worker", 1L, "普通任务", "generic", null, "0 * * * * *", "UTC",
				true, false, 1L);
		String genericLog = store.startLog(generic, "node", 1L);
		store.finishLog(generic, genericLog, "SUCCESS", null, null, null);
		TenantBroker.runAs(2L, tenant -> {
			assertEquals(0, store.logs("", "", "", 1, 10, List.of()).total());
			assertThrows(IllegalArgumentException.class, () -> store.deleteLog(genericLog, List.of()));
		});
		TenantBroker.runAs(1L, tenant -> {
			assertEquals(1, store.logs("", "", "", 1, 10, List.of("managed")).total());
			store.deleteLog(genericLog, List.of("managed"));
		});
	}

	@Test
	@SuppressWarnings("unchecked")
	void failedLogWriteStillSchedulesNextRun() {
		var store = mock(JobLogStore.class);
		doThrow(new IllegalStateException("db down")).when(store).failUnfinishedLogs(any(), any());
		var executor = new JobExecutor(store, new JobHandlerRegistry(), new ObjectMapper());
		var job = new JobDefinition("id", "worker", 1L, "demo", "generic", null, "0 * * * * *", "UTC", true, false, 1L);
		var complete = mock(ExecutionComplete.class);
		when(complete.getExecution())
			.thenReturn(new Execution(Instant.now(), new TaskInstance<>(JobExecutor.TASK_NAME, "id", job)));
		when(complete.getCause()).thenReturn(Optional.empty());
		ExecutionOperations<JobDefinition> operations = mock(ExecutionOperations.class);
		executor.failed(complete, operations);
		verify(operations).reschedule(eq(complete), any(Instant.class), eq(job));
	}

	@Test
	void documentedSqlFindsAndDeletesOnlyLegacySystemTasks() {
		String tenantJob = jobs.create(1L, new JobRequest("demo", "generic", "{}", "0 * * * * *", "UTC")).id();
		// 与早期 createSystemIfAbsent 相同的 ID 生成方式。
		String system = UUID.nameUUIDFromBytes("worker:system:cleanup".getBytes(StandardCharsets.UTF_8)).toString();
		legacy(system, null, "generic");
		assertEquals(List.of(system), jdbc.queryForList("SELECT task_instance FROM scheduled_tasks WHERE task_name = "
				+ "'frame-job' AND SUBSTRING(task_instance, 15, 1) = '3'", String.class));
		String delete = "DELETE FROM scheduled_tasks WHERE task_name = 'frame-job' AND task_instance = ? AND picked = FALSE";
		jdbc.update("UPDATE scheduled_tasks SET picked = TRUE WHERE task_instance = ?", system);
		assertEquals(0, jdbc.update(delete, system));
		jdbc.update("UPDATE scheduled_tasks SET picked = FALSE WHERE task_instance = ?", system);
		assertEquals(1, jdbc.update(delete, system));
		assertEquals("demo", jobs.get(1L, tenantJob).name());
	}

	@Test
	@SuppressWarnings("unchecked")
	void closesStaleRunningLogBeforeRunAndAfterFailedLogWrite() throws Exception {
		var store = mock(JobLogStore.class);
		when(store.serviceName()).thenReturn("worker");
		when(store.startLog(any(), any(), anyLong())).thenReturn("log");
		doThrow(new IllegalStateException("db down")).when(store).finishLog(any(), any(), any(), any(), any(), any());
		var registry = new JobHandlerRegistry();
		var beans = new DefaultListableBeanFactory();
		beans.registerSingleton("handlers", new Handlers());
		registry.initialize(beans);
		var executor = new JobExecutor(store, registry, new ObjectMapper());
		var job = new JobDefinition("id", "worker", 1L, "demo", "generic", null, "0 * * * * *", "UTC", true, false, 1L);
		var instance = new TaskInstance<>(JobExecutor.TASK_NAME, "id", job);
		var context = mock(ExecutionContext.class);
		when(context.getExecution())
			.thenReturn(new Execution(Instant.now(), instance, true, "node", null, null, 0, Instant.now(), 2));
		var complete = mock(ExecutionComplete.class);
		ExecutionOperations<JobDefinition> operations = mock(ExecutionOperations.class);
		executor.execute(instance, context).complete(complete, operations);
		var order = inOrder(store);
		order.verify(store).failUnfinishedLogs(eq(job), contains("上次执行"));
		order.verify(store).startLog(eq(job), eq("node"), anyLong());
		order.verify(store).finishLog(eq(job), eq("log"), eq("SUCCESS"), any(), any(), any());
		order.verify(store).failUnfinishedLogs(eq(job), contains("未能写入"));
		// 只安排下一次计划执行，不会重跑本次。
		verify(operations).reschedule(eq(complete), any(Instant.class), eq(job));
	}

	public static class Handlers {

		@FrameJobHandler("generic")
		public R<?> generic() {
			return R.ok();
		}

		@FrameJobHandler(value = "managed", applicationManaged = true)
		public R<?> managed() {
			return R.ok();
		}

	}

}
