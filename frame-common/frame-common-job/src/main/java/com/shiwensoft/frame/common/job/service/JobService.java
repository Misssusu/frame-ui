package com.shiwensoft.frame.common.job.service;

import com.github.kagkarlsson.scheduler.ScheduledExecution;
import com.github.kagkarlsson.scheduler.ScheduledExecutionsFilter;
import com.github.kagkarlsson.scheduler.Scheduler;
import com.github.kagkarlsson.scheduler.task.Task;
import com.shiwensoft.frame.common.job.handler.JobHandlerRegistry;
import com.shiwensoft.frame.common.job.model.JobDefinition;
import com.shiwensoft.frame.common.job.model.JobExecutionLog;
import com.shiwensoft.frame.common.job.model.JobPage;
import com.shiwensoft.frame.common.job.model.JobRequest;
import com.shiwensoft.frame.common.job.model.JobView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * 调度任务管理服务，任务按租户隔离，授权由管理入口校验。
 * <p>
 * 任务被领取执行后，修改、暂停、删除、手动触发一律拒绝。db-scheduler 的 reschedule 和 cancel
 * 只比较 picked，不比较版本，所以每个写操作先在事务中锁住调度行，再读取、检查和写入。
 */
public class JobService {

	private final JobLogStore logs;

	private final JobHandlerRegistry handlers;

	private final Scheduler scheduler;

	private final Task<JobDefinition> task;

	private final JdbcTemplate jdbc;

	private final TransactionTemplate transaction;

	private final String lockSql;

	/**
	 * @param logs 执行日志存储，同时提供当前服务名
	 * @param handlers 已注册的任务处理器
	 * @param scheduler 本服务的调度器
	 * @param task 本服务唯一的任务类型
	 * @param dataSource 与调度器相同的数据源，行锁与调度器读写使用同一事务连接
	 * @param table 已校验的调度表名
	 */
	public JobService(JobLogStore logs, JobHandlerRegistry handlers, Scheduler scheduler, Task<JobDefinition> task,
			DataSource dataSource, String table) {
		this.logs = logs;
		this.handlers = handlers;
		this.scheduler = scheduler;
		this.task = task;
		this.jdbc = new JdbcTemplate(dataSource);
		this.transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
		// 不改任何值的更新只为取得行锁，各数据库通用，无需区分 FOR UPDATE 方言。
		this.lockSql = "UPDATE " + table + " SET version = version WHERE task_name = ? AND task_instance = ?";
	}

	/**
	 * 列出可用于普通任务的处理器。
	 * @return 不含业务托管处理器的描述列表
	 */
	public List<JobHandlerRegistry.Descriptor> handlers() {
		return handlers.descriptors();
	}

	/**
	 * 查询当前服务中调用者租户的普通任务。
	 * @param tenantId 已登录用户的租户 ID，不可为 null
	 * @param name 任务名称片段；null 或空白表示不筛选
	 * @param enabled 启停状态；null 表示不筛选
	 * @param current 页码，从 1 开始
	 * @param size 每页条数
	 * @return 按创建时间倒序排列的任务分页
	 */
	public JobPage<JobView> page(Long tenantId, String name, Boolean enabled, int current, int size) {
		return page(tenantId, name, enabled, current, size, null);
	}

	/**
	 * 查询当前服务中调用者租户的任务。
	 * @param handler 为 null 时只查普通任务并按创建时间倒序；否则只查该处理器的任务并按名称排序
	 */
	public JobPage<JobView> page(Long tenantId, String name, Boolean enabled, int current, int size, String handler) {
		// task_data 由引擎序列化，使用原生查询后按服务、租户筛选，再排序分页。
		var matches = scheduler
			.getScheduledExecutionsForTask(task.getName(), JobDefinition.class, ScheduledExecutionsFilter.all())
			.stream()
			.filter(execution -> Objects.nonNull(execution.getData()))
			.filter(execution -> handler == null ? !handlers.applicationManaged(execution.getData().handler())
					: handler.equals(execution.getData().handler()))
			.filter(execution -> logs.serviceName().equals(execution.getData().serviceName()))
			.filter(execution -> tenantId.equals(execution.getData().tenantId()))
			.filter(execution -> !StringUtils.hasText(name) || execution.getData().name().contains(name))
			.filter(execution -> Objects.isNull(enabled) || enabled == execution.getData().enabled())
			.map(execution -> view(execution.getData(), execution))
			.sorted(handler == null ? Comparator.comparingLong(JobView::createdAt).reversed().thenComparing(JobView::id)
					: Comparator.comparing(JobView::name, String.CASE_INSENSITIVE_ORDER).thenComparing(JobView::id))
			.toList();
		return new JobPage<>(matches.stream().skip((long) (current - 1) * size).limit(size).toList(), matches.size());
	}

	/**
	 * 拒绝业务托管处理器。
	 * @param handler 处理器名称
	 * @throws IllegalArgumentException 处理器由业务模块托管
	 */
	public void requireGenericHandler(String handler) {
		if (handlers.applicationManaged(handler)) {
			throw new IllegalArgumentException("请从所属业务模块管理任务");
		}
	}

	/**
	 * 读取本租户的一个任务。
	 * @throws IllegalArgumentException 任务不存在，或不属于当前服务和租户
	 */
	public JobView get(Long tenantId, String id) {
		ScheduledExecution<Object> execution = find(tenantId, id);
		return view((JobDefinition) execution.getData(), execution);
	}

	/**
	 * 在调用方事务中锁住调度行后读取任务，行锁保持到调用方事务结束，供业务模块在同一事务里先做权限判断再修改任务。
	 * 必须在该事务首次读取调度表之前调用，否则可重复读隔离级别下可能读到加锁前的快照。
	 * @throws IllegalStateException 未开启事务
	 * @throws IllegalArgumentException 任务不存在，或不属于当前服务和租户
	 */
	public JobView lockView(Long tenantId, String id) {
		if (!TransactionSynchronizationManager.isActualTransactionActive()) {
			throw new IllegalStateException("任务行锁必须在事务中使用");
		}
		lock(id);
		return get(tenantId, id);
	}

	/**
	 * 创建暂停状态的任务。
	 * @param tenantId 任务所属租户，不可为 null
	 * @param request 任务定义；处理器须已注册，Cron 和时区须有效
	 * @return 新任务
	 * @throws IllegalArgumentException 处理器未注册或 Cron 无效
	 */
	public JobView create(Long tenantId, JobRequest request) {
		validate(request);
		JobDefinition job = new JobDefinition(UUID.randomUUID().toString(), logs.serviceName(), tenantId,
				request.name(), request.handler(), request.parameters(), request.cron(), request.zone(), false, false,
				System.currentTimeMillis());
		scheduler.schedule(task.instance(job.id(), job), JobSchedules.PAUSED);
		return get(tenantId, job.id());
	}

	/**
	 * 修改任务的名称、处理器、参数和计划，保留启停状态。
	 * @throws IllegalArgumentException 任务不存在、处理器未注册或 Cron 无效
	 * @throws IllegalStateException 任务正在执行
	 */
	public JobView update(Long tenantId, String id, JobRequest request) {
		validate(request);
		return locked(id, () -> {
			JobDefinition changed = idle(tenantId, id).withRequest(request);
			reschedule(changed, JobSchedules.next(changed));
			return get(tenantId, id);
		});
	}

	/**
	 * 删除任务；已有执行日志保留。
	 * @throws IllegalArgumentException 任务不存在
	 * @throws IllegalStateException 任务正在执行
	 */
	public void delete(Long tenantId, String id) {
		locked(id, () -> {
			idle(tenantId, id);
			scheduler.cancel(task.instance(id));
			return null;
		});
	}

	/**
	 * 启用任务并按 Cron 计算下一次执行时间。
	 * @throws IllegalArgumentException 任务不存在或处理器未注册
	 * @throws IllegalStateException 任务正在执行
	 */
	public void enable(Long tenantId, String id) {
		locked(id, () -> {
			JobDefinition job = idle(tenantId, id);
			handlers.require(job.handler());
			JobDefinition enabled = job.withState(true, false);
			reschedule(enabled, JobSchedules.next(enabled));
			return null;
		});
	}

	/**
	 * 暂停任务，不再计划下一次执行。
	 * @throws IllegalArgumentException 任务不存在
	 * @throws IllegalStateException 任务正在执行
	 */
	public void pause(Long tenantId, String id) {
		locked(id, () -> {
			reschedule(idle(tenantId, id).withState(false, false), JobSchedules.PAUSED);
			return null;
		});
	}

	/**
	 * 立即触发一次任务，不改变启停状态。
	 * @throws IllegalArgumentException 任务不存在或处理器未注册
	 * @throws IllegalStateException 任务正在执行或已触发
	 */
	public void runNow(Long tenantId, String id) {
		locked(id, () -> {
			JobDefinition job = idle(tenantId, id);
			handlers.require(job.handler());
			reschedule(job.withState(job.enabled(), true), Instant.now());
			return null;
		});
		scheduler.triggerCheckForDueExecutions();
	}

	/**
	 * 查询本租户普通任务的执行日志；业务托管处理器的历史日志由所属模块展示，这里排除。
	 * @see JobLogStore#logs
	 */
	public JobPage<JobExecutionLog> logs(String jobId, String name, String status, int current, int size) {
		return logs.logs(jobId, name, status, current, size, handlers.managedHandlers());
	}

	/**
	 * 删除本租户普通任务的一条已结束日志，不能删除业务托管处理器的历史日志。
	 * @see JobLogStore#deleteLog
	 */
	public void deleteLog(String id) {
		logs.deleteLog(id, handlers.managedHandlers());
	}

	private void validate(JobRequest request) {
		handlers.require(request.handler());
		JobSchedules.next(request.cron(), request.zone());
	}

	private ScheduledExecution<Object> find(Long tenantId, String id) {
		return scheduler.getScheduledExecution(task.instance(id))
			.filter(execution -> execution.getData() instanceof JobDefinition job
					&& logs.serviceName().equals(job.serviceName()) && Objects.equals(tenantId, job.tenantId()))
			.orElseThrow(() -> new IllegalArgumentException("任务不存在"));
	}

	/** 取出未在执行的任务；正在执行或已手动触发、尚未开始的任务不允许任何修改。 */
	private JobDefinition idle(Long tenantId, String id) {
		ScheduledExecution<Object> execution = find(tenantId, id);
		JobDefinition job = (JobDefinition) execution.getData();
		if (execution.isPicked() || job.manualRequested()) {
			throw new IllegalStateException("任务正在执行，请等本次执行结束后再操作");
		}
		return job;
	}

	/** 加入调用方事务或新开事务，先锁调度行再执行读取、检查和写入。 */
	private <T> T locked(String id, Supplier<T> action) {
		return transaction.execute(status -> {
			lock(id);
			return action.get();
		});
	}

	private void lock(String id) {
		jdbc.update(lockSql, task.getName(), id);
	}

	private void reschedule(JobDefinition job, Instant when) {
		scheduler.reschedule(task.instance(job.id()), when, job);
	}

	private static JobView view(JobDefinition job, ScheduledExecution<?> execution) {
		return JobView.of(job, execution.isPicked(),
				job.enabled() || job.manualRequested() ? execution.getExecutionTime().toEpochMilli() : null);
	}

}
