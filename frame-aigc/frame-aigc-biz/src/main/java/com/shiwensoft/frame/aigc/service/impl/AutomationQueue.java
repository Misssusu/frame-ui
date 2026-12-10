package com.shiwensoft.frame.aigc.service.impl;

import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import javax.sql.DataSource;

import cn.hutool.json.JSONUtil;
import com.github.kagkarlsson.scheduler.Scheduler;
import com.github.kagkarlsson.scheduler.SchedulerName;
import com.github.kagkarlsson.scheduler.task.Task;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.shiwensoft.frame.aigc.entity.AiAutomationRunEntity;
import com.shiwensoft.frame.aigc.mapper.AiAutomationRunMapper;
import com.shiwensoft.frame.common.job.model.JobView;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 长时间的 OpenCode 执行使用独立线程池，避免占满 CRON 入队线程。 */
@Component
public class AutomationQueue {

	static final int CRON_BATCH_SIZE = 16;

	private final AiAutomationRunMapper runs;

	private final Task<CronBacklog> backlog;

	private final Task<Void> task;

	private final Scheduler scheduler;

	public AutomationQueue(DataSource source, AutomationRunner runner, AiAutomationRunMapper runs,
			TransactionTemplate transactions) {
		this.runs = runs;
		backlog = Tasks.custom("aigc-cron-backlog", CronBacklog.class)
			.onDeadExecution((done, ops) -> ops.reschedule(done, done.getExecution().getExecutionTime()))
			.onFailure((done, ops) -> ops.reschedule(done, Instant.now().plusSeconds(5)))
			.execute((instance, execution) -> (done, ops) -> transactions.executeWithoutResult(status -> {
				var batch = instance.getData();
				var next = enqueueBatch(batch);
				if (next == null || next.isAfter(batch.until()))
					ops.remove();
				else
					ops.reschedule(done, next, batch.from(next));
			}));
		task = Tasks.custom("aigc-run", Void.class).onDeadExecution((done, ops) -> {
			String id = done.getExecution().taskInstance.getId();
			if (runner.recover(id))
				ops.reschedule(done, Instant.now());
			else
				ops.remove();
		}).onFailure((done, ops) -> {
			if (runner.recover(done.getExecution().taskInstance.getId()))
				ops.reschedule(done, Instant.now().plusSeconds(5));
			else
				ops.remove();
		}).execute((instance, execution) -> {
			boolean waiting = runner.execute(instance.getId());
			return (done, ops) -> {
				if (waiting)
					ops.reschedule(done, Instant.now().plusSeconds(5));
				else
					ops.remove();
			};
		});
		scheduler = Scheduler.create(new TransactionAwareDataSourceProxy(source), task, backlog)
			.tableName("ai_automation_dispatch")
			.alwaysPersistTimestampInUTC()
			.schedulerName(new SchedulerName.Fixed("automation-" + UUID.randomUUID()))
			.heartbeatInterval(Duration.ofSeconds(15))
			.shutdownMaxWait(Duration.ofSeconds(30))
			.threads(4)
			.pollingInterval(Duration.ofMinutes(1))
			.build();
	}

	@PostConstruct
	void start() {
		scheduler.start();
	}

	@PreDestroy
	void stop() {
		scheduler.stop();
	}

	/** 在调用方事务内固化到期区间。超出首批的部分用旧计划快照在后台补齐。 */
	Instant enqueueDue(JobView job, long tenant, Instant scheduledAt, Instant startup) {
		var cron = CronExpression.parse(job.cron());
		var zone = ZoneId.of(job.zone());
		var first = scheduledAt.isBefore(startup) ? cron.next(startup.atZone(zone)) : scheduledAt.atZone(zone);
		if (first == null)
			return null;
		Instant until = Instant.now();
		var batch = new CronBacklog(job.id(), job.name(), job.parameters(), tenant, job.cron(), job.zone(),
				first.toInstant(), until);
		var next = enqueueBatch(batch);
		if (next == null || next.isAfter(until))
			return next;

		scheduler.schedule(backlog.instance(UUID.randomUUID().toString(), batch.from(next)), next);
		var future = cron.next(until.atZone(zone));
		return future == null ? null : future.toInstant();
	}

	private Instant enqueueBatch(CronBacklog batch) {
		var cron = CronExpression.parse(batch.cron());
		var due = batch.first().atZone(ZoneId.of(batch.zone()));
		for (int i = 0; i < CRON_BATCH_SIZE && due != null && !due.toInstant().isAfter(batch.until()); i++) {
			enqueue(batch.taskId(), batch.name(), batch.parameters(), batch.tenant(), "CRON", due.toInstant());
			due = cron.next(due);
		}
		return due == null ? null : due.toInstant();
	}

	private record CronBacklog(String taskId, String name, String parameters, long tenant, String cron,
			String zone, Instant first, Instant until) implements Serializable {
		CronBacklog from(Instant next) {
			return new CronBacklog(taskId, name, parameters, tenant, cron, zone, next, until);
		}
	}

	void enqueue(JobView job, long tenant, String trigger, Instant planned) {
		enqueue(job.id(), job.name(), job.parameters(), tenant, trigger, planned);
	}

	private void enqueue(String taskId, String name, String snapshot, long tenant, String trigger, Instant planned) {
		var parameters = JSONUtil.parseObj(snapshot);
		var run = new AiAutomationRunEntity();
		run.setTenantId(tenant);
		run.setTaskId(taskId);
		run.setName(name);
		run.setExecutorId(parameters.getLong("executorId"));
		run.setExecutor(parameters.getStr("executor"));
		run.setPrompt(parameters.getStr("prompt"));
		run.setSkills(parameters.getStr("skills"));
		enqueue(run, trigger, planned);
	}

	void enqueue(AiAutomationRunEntity run, String trigger, Instant planned) {
		String id = "CRON".equals(trigger)
				? UUID.nameUUIDFromBytes((run.getTaskId() + "/" + planned).getBytes(StandardCharsets.UTF_8)).toString()
				: UUID.randomUUID().toString();
		run.setId(id);
		run.setPlanned(planned.toEpochMilli());
		run.setTriggerType(trigger);
		run.setStatus("WAITING");
		try {
			runs.insert(run);
		}
		catch (DuplicateKeyException duplicate) {
			if (!"CRON".equals(trigger))
				throw duplicate;
			return;
		}
		scheduler.schedule(task.instance(id), Instant.now());
	}

}
