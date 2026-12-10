package com.shiwensoft.frame.aigc.service.impl;

import java.time.Duration;
import java.time.Instant;
import com.shiwensoft.frame.common.job.model.JobView;
import java.nio.file.Path;
import org.junit.jupiter.api.io.TempDir;
import org.awaitility.Awaitility;
import com.shiwensoft.frame.common.file.core.FileProperties;
import com.shiwensoft.frame.common.file.local.LocalFileTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.shiwensoft.frame.aigc.constant.AgentRunStatus;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiAutomationForm;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.mapper.AiAutomationRunMapper;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.aigc.support.a2a.*;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.job.DbJobAutoConfiguration;
import com.shiwensoft.frame.common.job.properties.JobProperties;
import com.shiwensoft.frame.common.job.service.*;
import com.shiwensoft.frame.common.security.service.FrameUser;
import com.shiwensoft.frame.common.security.component.PermissionService;
import org.springframework.security.access.AccessDeniedException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;
import reactor.core.publisher.Flux;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** 使用已初始化、可丢弃的 MySQL 测试库。模型端返回固定事件，调度、入队、恢复与文件快照使用真实数据库。 */
@EnabledIfEnvironmentVariable(named = "PIGX_AUTOMATION_TEST_JDBC", matches = ".+")
class AutomationQueueTests {

	@Test
	@Timeout(240)
	void queuesSnapshotsWhileBusyAndKeepsEachRunsFiles(@TempDir Path directory) throws Exception {
		var source = dataSource();
		var jdbc = new JdbcTemplate(source);
		var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
		long tenant = 1L;
		String name = "automation-" + UUID.randomUUID();
		var principal = mock(FrameUser.class);
		when(principal.getTenantId()).thenReturn(tenant);
		when(principal.getId()).thenReturn(2L);
		when(principal.getUsername()).thenReturn(name);
		var models = mock(ModelProvider.class);
		var model = new AiModelEntity();
		model.setModelName("test-chat");
		when(models.resolveRuntimeModel(null, ModelTypeEnums.CHAT)).thenReturn(model);
		var agent = mock(AgentExecutionFacade.class);
		var busy = new AtomicBoolean(true);
		when(agent.execute(any(), any())).thenAnswer(invocation -> {
			if (busy.getAndSet(false))
				return Flux.error(new AgentBusyException("busy"));
			AgentExecutionRequest request = invocation.getArgument(0);
			assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
			assertThat(TenantContextHolder.getTenantId()).isEqualTo(tenant);
			assertThat(request.getUsername()).isEqualTo(name);
			BiConsumer<String, byte[]> archive = invocation.getArgument(1);
			archive.accept(request.getContextId() + "/daily.txt", request.getContextId().getBytes());
			archive.accept(request.getContextId() + "/second.txt", new byte[] { 42 });
			var terminal = new AiMessageResultDTO.AgentInfo();
			terminal.setStatus(AgentRunStatus.SUCCESS.getCode());
			return Flux.just(AgentExecutionEvent.of(AgentEventType.STATUS, "AGENT_RUNNING"),
					AgentExecutionEvent.of(AgentEventType.MESSAGE, request.getUserPrompt()),
					AgentExecutionEvent.terminal(AgentEventType.COMPLETED, terminal));
		});
		var session = mappers(source);
		var runs = session.getMapper(AiAutomationRunMapper.class);
		var storage = new FileProperties();
		storage.getLocal().setBasePath(directory.toString());
		var files = new AutomationArtifacts(new LocalFileTemplate(storage), storage);
		var runner = new AutomationRunner(runs, files, mock(AiSkillsService.class), models, agent, tx);
		var queue = new AutomationQueue(source, runner, runs, tx);
		var cfg = new DbJobAutoConfiguration();
		var registry = cfg.jobHandlerRegistry();
		var logs = mock(JobLogStore.class);
		when(logs.serviceName()).thenReturn("automation-test");
		var props = new JobProperties();
		props.setPollingInterval(Duration.ofMillis(150));
		var beans = new DefaultListableBeanFactory();
		var executor = cfg.jobExecutor(logs, registry,
				beans.getBeanProvider(com.fasterxml.jackson.databind.ObjectMapper.class));
		var jobTask = cfg.frameJobTask(executor);
		var scheduler = cfg.frameJobScheduler(source, jobTask, props, logs);
		var jobs = cfg.jobService(logs, registry, scheduler, jobTask, source, props);
		var proxy = new ProxyFactory(new AutomationServiceImpl(runs, files, jobs, queue, mock(AiSkillsService.class), new PermissionService()));
		proxy.setProxyTargetClass(true);
		proxy.addAdvice(new TransactionInterceptor(tx.getTransactionManager(), new AnnotationTransactionAttributeSource()));
		var service = (AutomationServiceImpl) proxy.getProxy();
		beans.registerSingleton("automation", service);
		registry.initialize(beans);
		TenantContextHolder.setTenantId(tenant);
		SecurityContextHolder.getContext()
			.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
		try {
			var form = new AiAutomationForm(null, name, "first", "* * * * * *", List.of(), false);
			String longPrompt = "中".repeat(15_999) + "末";
			tx.executeWithoutResult(s -> service.save(new AiAutomationForm(null, name, longPrompt, form.cron(), List.of(), false), true));
			String id = jobs.page(tenant, name, null, 1, 1, "aigc.automation").records().get(0).id();
			assertThat(jobs.page(tenant, name, null, 1, 1).total()).isZero();
			assertThat(cn.hutool.json.JSONUtil.parseObj(jobs.get(tenant, id).parameters()).getStr("prompt")).isEqualTo(longPrompt);
			tx.executeWithoutResult(s -> service.save(new AiAutomationForm(id, name, form.prompt(), form.cron(), List.of(), false), false));
			assertThat(jobs.get(tenant, id).enabled()).isFalse();
			assertThat(service.page(false, name, null, null, 1, 1).get("total")).isEqualTo(1L);
			assertThatThrownBy(() -> service.toggle(id, true)).isInstanceOf(AccessDeniedException.class);
			SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
					principal, null, AuthorityUtils.createAuthorityList("knowledge_automation_run")));
			tx.executeWithoutResult(s -> service.toggle(id, true));
			SecurityContextHolder.getContext().setAuthentication(
					UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
			assertThatThrownBy(() -> service.save(new AiAutomationForm(id, name, "changed", form.cron(), List.of(), false), false))
				.isInstanceOf(AccessDeniedException.class);
			scheduler.start();
			waitFor(() -> jdbc.queryForObject("SELECT COUNT(*) FROM ai_automation_run WHERE task_id=?", Integer.class,
					id) >= 2);
			tx.executeWithoutResult(s -> service.toggle(id, false));
			tx.executeWithoutResult(s -> service
				.save(new AiAutomationForm(id, name, "second", form.cron(), List.of(), false), false));
			tx.executeWithoutResult(s -> service.manual(id));
			service.delete(id);
			assertThat(service.page(false, name, null, null, 1, 1).get("total")).isEqualTo(0L);
			queue.start();
			// 三次执行可能需要三个完整的分钟轮询，另留时间完成最后一次。
			Awaitility.await().atMost(210, TimeUnit.SECONDS).until(() -> jdbc.queryForObject(
					"SELECT COUNT(*) FROM ai_automation_run WHERE task_id=? AND status<>'SUCCESS'", Integer.class,
					id) == 0);
			var results = jdbc.queryForList("SELECT result FROM ai_automation_run WHERE task_id=? ORDER BY planned,seq",
					String.class, id);
			var history = service.page(true, name, id, "SUCCESS", 1, 1);
			assertThat(history.get("total")).isEqualTo((long) results.size());
			assertThat(results).startsWith("first", "first").endsWith("second");
			for (String runId : jdbc.queryForList("SELECT id FROM ai_automation_run WHERE task_id=?", String.class, id)) {
				var detail = service.detail(runId);
				assertThat(detail).containsKeys("trigger_type", "files");
				var entries = AutomationArtifacts.list(jdbc.queryForObject(
						"SELECT files FROM ai_automation_run WHERE id=?", String.class, runId));
				assertThat(entries).extracting(entry -> entry.get("name")).containsExactly("daily.txt", "second.txt");
				assertThat(service.download(runId, entries.get(0).get("id")).content()).isEqualTo(runId.getBytes());
				assertThat(service.download(runId, entries.get(1).get("id")).content()).containsExactly(42);
			}
		}
		finally {
			queue.stop();
			scheduler.stop();
			SecurityContextHolder.clearContext();
			TenantContextHolder.clear();
		}
	}

	@Test
	@Timeout(240)
	void resumesFrozenCronBacklogInBatchesAfterRestart() throws Exception {
		var source = dataSource();
		var jdbc = new JdbcTemplate(source);
		var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
		var runs = mappers(source).getMapper(AiAutomationRunMapper.class);
		var runner = mock(AutomationRunner.class);
		var queue = new AutomationQueue(source, runner, runs, tx);
		var id = UUID.randomUUID().toString();
		var first = Instant.ofEpochSecond(Instant.now().getEpochSecond() - 2L * AutomationQueue.CRON_BATCH_SIZE);
		var job = new JobView(id, "原计划", "aigc.automation",
				"{\"prompt\":\"旧提示词\",\"skills\":\"\",\"executorId\":2,\"executor\":\"batch-test\"}",
				"* * * * * *", "Asia/Shanghai", true, false, first.toEpochMilli(), first.toEpochMilli());
		Instant next = tx.execute(status -> queue.enqueueDue(job, 1, first, first.minusSeconds(1)));
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_automation_run WHERE task_id=?", Integer.class, id))
			.isEqualTo(AutomationQueue.CRON_BATCH_SIZE);
		var resumed = new AutomationQueue(source, runner, runs, tx);
		resumed.start();
		try {
			int expected = Math.toIntExact(next.getEpochSecond() - first.getEpochSecond());
			waitFor(() -> jdbc.queryForObject("SELECT COUNT(*) FROM ai_automation_run WHERE task_id=? AND prompt=?",
					Integer.class, id, "旧提示词") == expected);
			var times = jdbc.queryForList("SELECT planned FROM ai_automation_run WHERE task_id=? ORDER BY planned",
					Long.class, id);
			for (int i = 0; i < expected; i++)
				assertThat(times.get(i)).isEqualTo(first.plusSeconds(i).toEpochMilli());
		}
		finally {
			resumed.stop();
		}
	}

	@Test
	void interruptionReleasesUnstartedWorkAndPreservesUnknownResults() throws Exception {
		var source = dataSource();
		var jdbc = new JdbcTemplate(source);
		var runner = new AutomationRunner(mappers(source).getMapper(AiAutomationRunMapper.class), null, null, null, null, null);
		for (String status : List.of("WAITING", "RUNNING")) {
			String id = UUID.randomUUID().toString();
			jdbc.update("""
					INSERT INTO ai_automation_run(id,tenant_id,task_id,name,prompt,skills,executor_id,executor,
						trigger_type,planned,status,claim_token) VALUES (?,1,?,'probe','prompt','',1,?,'MANUAL',0,?,?)
					""", id, id, id, status, UUID.randomUUID().toString());
			boolean unstarted = status.equals("WAITING");
			assertThat(runner.recover(id)).isEqualTo(unstarted);
			var row = jdbc.queryForMap("SELECT status,claim_token FROM ai_automation_run WHERE id=?", id);
			assertThat(row.get("status")).isEqualTo(unstarted ? "WAITING" : "UNKNOWN");
			assertThat(row.get("claim_token")).isNull();
		}
	}

	@Test
	@Timeout(60)
	void cancelStopsRunningAgentAndKeepsCancelledResult() throws Exception {
		var source = dataSource();
		var jdbc = new JdbcTemplate(source);
		var runs = mappers(source).getMapper(AiAutomationRunMapper.class);
		var models = mock(ModelProvider.class);
		var model = new AiModelEntity();
		model.setModelName("test-chat");
		when(models.resolveRuntimeModel(null, ModelTypeEnums.CHAT)).thenReturn(model);
		var agent = mock(AgentExecutionFacade.class);
		var stopped = new java.util.concurrent.CountDownLatch(1);
		when(agent.execute(any(), any())).thenReturn(Flux
			.concat(Flux.just(AgentExecutionEvent.of(AgentEventType.STATUS, "AGENT_RUNNING")), Flux.<AgentExecutionEvent>never())
			.doOnCancel(stopped::countDown));
		var runner = new AutomationRunner(runs, null, mock(AiSkillsService.class), models, agent,
				new TransactionTemplate(new DataSourceTransactionManager(source)));
		String id = UUID.randomUUID().toString();
		jdbc.update("""
				INSERT INTO ai_automation_run(id,tenant_id,task_id,name,prompt,skills,executor_id,executor,
					trigger_type,planned,status) VALUES (?,1,?,'cancel-probe','prompt','',1,?,'MANUAL',0,'WAITING')
				""", id, id, id);
		var execution = java.util.concurrent.CompletableFuture.supplyAsync(() -> runner.execute(id));
		try {
			waitFor(() -> "RUNNING".equals(jdbc.queryForObject("SELECT status FROM ai_automation_run WHERE id=?", String.class, id)));
			assertThat(runs.cancel(2, id, System.currentTimeMillis(), "其他租户")).isZero();
			assertThat(runs.cancel(1, id, System.currentTimeMillis(), "已取消")).isEqualTo(1);
			assertThat(execution.get(15, java.util.concurrent.TimeUnit.SECONDS)).isFalse();
			assertThat(stopped.getCount()).isZero();
			var row = jdbc.queryForMap("SELECT status,result,claim_token FROM ai_automation_run WHERE id=?", id);
			assertThat(row.get("status")).isEqualTo("CANCELLED");
			assertThat(row.get("result")).isEqualTo("已取消");
			assertThat(row.get("claim_token")).isNull();
			assertThat(runs.cancel(1, id, System.currentTimeMillis(), "重复取消")).isZero();
		}
		finally {
			jdbc.update("DELETE FROM ai_automation_run WHERE id=?", id);
		}
	}

	@Test
	void failedRunKeepsModelRetryLog() throws Exception {
		var source = dataSource();
		var jdbc = new JdbcTemplate(source);
		var runs = mappers(source).getMapper(AiAutomationRunMapper.class);
		var models = mock(ModelProvider.class);
		var model = new AiModelEntity();
		model.setModelName("test-chat");
		when(models.resolveRuntimeModel(null, ModelTypeEnums.CHAT)).thenReturn(model);
		var agent = mock(AgentExecutionFacade.class);
		var failed = new AiMessageResultDTO.AgentInfo();
		failed.setStatus(AgentRunStatus.FAILED.getCode());
		failed.setError("Agent 执行超时");
		when(agent.execute(any(), any())).thenReturn(Flux.just(AgentExecutionEvent.of(AgentEventType.STATUS, "AGENT_RUNNING"),
				AgentExecutionEvent.of(AgentEventType.MODEL_RETRY, "模型调用失败，2 秒后第 1 次重试"),
				AgentExecutionEvent.terminal(AgentEventType.COMPLETED, failed)));
		var runner = new AutomationRunner(runs, null, mock(AiSkillsService.class), models, agent,
				new TransactionTemplate(new DataSourceTransactionManager(source)));
		String id = UUID.randomUUID().toString();
		jdbc.update("""
				INSERT INTO ai_automation_run(id,tenant_id,task_id,name,prompt,skills,executor_id,executor,
					trigger_type,planned,status) VALUES (?,1,?,'retry-log-probe','prompt','',1,?,'MANUAL',0,'WAITING')
				""", id, id, id);
		try {
			assertThat(runner.execute(id)).isFalse();
			var row = jdbc.queryForMap("SELECT status,result FROM ai_automation_run WHERE id=?", id);
			assertThat(row.get("status")).isEqualTo("FAILED");
			assertThat((String) row.get("result")).startsWith("Agent 执行超时\n\n执行日志：\n")
				.matches("(?s).*\\d{2}:\\d{2}:\\d{2} 模型调用失败，2 秒后第 1 次重试$");
		}
		finally {
			jdbc.update("DELETE FROM ai_automation_run WHERE id=?", id);
		}
	}

	private static DriverManagerDataSource dataSource() {
		var env = System.getenv();
		return new DriverManagerDataSource(env.get("PIGX_AUTOMATION_TEST_JDBC"),
				env.getOrDefault("PIGX_AUTOMATION_TEST_USER", "root"), env.getOrDefault("PIGX_AUTOMATION_TEST_PASSWORD", ""));
	}

	private static SqlSessionTemplate mappers(DriverManagerDataSource source) throws Exception {
		var factory = new MybatisSqlSessionFactoryBean();
		factory.setDataSource(source);
		var config = new GlobalConfig();
		config.setDbConfig(new GlobalConfig.DbConfig().setInsertStrategy(FieldStrategy.NOT_EMPTY));
		factory.setGlobalConfig(config);
		var plugins = new MybatisPlusInterceptor();
		plugins.addInnerInterceptor(new PaginationInnerInterceptor());
		factory.setPlugins(plugins);
		factory.setMapperLocations(new ClassPathResource("mapper/AiAutomationRunMapper.xml"));
		return new SqlSessionTemplate(factory.getObject());
	}

	private static void waitFor(java.util.function.BooleanSupplier condition) throws InterruptedException {
		// 重试和分批补齐可能需要多个一分钟轮询周期。
		long deadline = System.nanoTime() + Duration.ofMinutes(3).toNanos();
		while (System.nanoTime() < deadline && !condition.getAsBoolean())
			Thread.sleep(150);
		assertThat(condition.getAsBoolean()).isTrue();
	}

}
