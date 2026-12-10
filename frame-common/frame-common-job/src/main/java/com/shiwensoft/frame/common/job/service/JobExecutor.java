package com.shiwensoft.frame.common.job.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.task.CompletionHandler;
import com.github.kagkarlsson.scheduler.task.ExecutionComplete;
import com.github.kagkarlsson.scheduler.task.ExecutionContext;
import com.github.kagkarlsson.scheduler.task.ExecutionOperations;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.job.handler.JobContext;
import com.shiwensoft.frame.common.job.handler.JobHandlerRegistry;
import com.shiwensoft.frame.common.job.model.JobDefinition;
import lombok.extern.slf4j.Slf4j;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Objects;

/**
 * 执行一次调度并决定下一次执行时间。任务被领取后，管理操作一律拒绝修改，
 * 所以执行期间 task_data 不会变，直接使用 db-scheduler 领取时读到的数据即可。
 */
@Slf4j
public class JobExecutor {

	/** db-scheduler 中本模块唯一的任务类型名，即调度表 task_name 列的值。 */
	public static final String TASK_NAME = "frame-job";

	private final JobLogStore store;

	private final JobHandlerRegistry handlers;

	private final ObjectMapper mapper;

	/**
	 * @param store 执行日志存储，同时提供当前服务名
	 * @param handlers 已注册的任务处理器
	 * @param mapper 用于把处理器返回的 R 结果序列化为日志快照
	 */
	public JobExecutor(JobLogStore store, JobHandlerRegistry handlers, ObjectMapper mapper) {
		this.store = store;
		this.handlers = handlers;
		this.mapper = mapper;
	}

	/**
	 * db-scheduler 的执行回调：在任务租户上下文中调用处理器，普通任务写入执行日志。
	 * 已停用且未手动触发的任务不执行，只计算下一次时间。
	 * @param instance 已被本节点领取的任务实例，数据为领取时读到的任务定义
	 * @param execution 本次执行的上下文，提供计划时间和执行节点
	 * @return 成功收尾回调：结束日志，并按处理器指定时间或 Cron 安排下一次执行
	 * @throws IllegalStateException 任务属于其他服务，说明调度表被多个服务共用
	 * @throws RuntimeException 处理器失败、返回失败结果或未返回 R；db-scheduler 随后调用 {@link #failed}
	 */
	public CompletionHandler<JobDefinition> execute(TaskInstance<JobDefinition> instance, ExecutionContext execution) {
		JobDefinition job = instance.getData();
		if (!store.serviceName().equals(job.serviceName())) {
			throw new IllegalStateException("调度表被多个服务共用，请为每个服务配置独立的 frame.job.table-name");
		}
		if (!job.enabled() && !job.manualRequested()) {
			return (complete, operations) -> finish(job, complete, operations);
		}

		if (Objects.isNull(job.tenantId())) {
			log.warn("任务 {}（{}）是早期版本创建的无租户系统任务，租户无法管理；如需停用请按 JobDefinition 说明由运维删除", job.id(),
					job.name());
		}
		Instant scheduledAt = execution.getExecution().getExecutionTime();
		// 日志读写依赖租户插件，执行侧必须在无租户上下文中按 UUID 定位。
		TenantContextHolder.clear();
		String logId = startLog(job, execution.getExecution().pickedBy, scheduledAt);
		JobContext context = new JobContext(job.id(), job.tenantId(), job.parameters(), scheduledAt);
		String resultJson = null;
		try {
			R<?> result = TenantBroker.applyAs(job.tenantId(),
					tenant -> handlers.require(job.handler()).execute(context));
			if (result == null)
				throw new IllegalStateException("任务未返回 R 结果");
			var snapshot = new LinkedHashMap<String, Object>();
			snapshot.put("code", result.getCode());
			snapshot.put("msg", result.getMsg());
			snapshot.put("data", result.getData());
			resultJson = mapper.writeValueAsString(snapshot);
			if (!result.isOk())
				throw new IllegalStateException(
						result.getMsg() == null ? "任务返回失败结果，code=" + result.getCode() : result.getMsg());
		}
		catch (Exception ex) {
			throw new JobExecutionFailure(logId, context.messages(), resultJson, ex);
		}
		finally {
			TenantContextHolder.clear();
		}
		String snapshot = resultJson;
		return (complete, operations) -> {
			record(job, () -> store.finishLog(job, logId, "SUCCESS", context.messages(), null, snapshot));
			if (job.enabled() && context.nextExecution() != null) {
				operations.reschedule(complete, context.nextExecution(), job.withState(true, false));
			}
			else {
				finish(job, complete, operations);
			}
		};
	}

	/**
	 * db-scheduler 的失败回调：结束本次日志，不重试本次执行，直接按计划进入下一轮。
	 * 日志写入失败也照常重新调度。
	 * @param complete 失败的执行，原因可能是处理器异常或收尾时的持久化异常
	 * @param operations 用于重新调度该执行
	 */
	public void failed(ExecutionComplete complete, ExecutionOperations<JobDefinition> operations) {
		JobDefinition job = data(complete);
		if (complete.getCause().orElse(null) instanceof JobExecutionFailure failure) {
			record(job, () -> store.finishLog(job, failure.logId, "FAILED", failure.messages, stackTrace(failure),
					failure.resultJson));
		}
		else {
			record(job, () -> store.failUnfinishedLogs(job, "任务执行或结果持久化失败，请检查服务日志"));
		}
		finish(job, complete, operations);
	}

	/**
	 * db-scheduler 的死亡执行回调：执行节点心跳丢失，结果未知。
	 * 业务托管任务由所属模块处理并继续下一轮；普通任务结束未完成的日志并暂停，等管理员检查，不自动重试。
	 * @param complete 被判定为死亡的执行
	 * @param operations 用于重新调度该执行
	 */
	public void abandoned(ExecutionComplete complete, ExecutionOperations<JobDefinition> operations) {
		JobDefinition job = data(complete);
		if (handlers.applicationManaged(job.handler())) {
			finish(job, complete, operations);
			return;
		}
		record(job, () -> store.failUnfinishedLogs(job, "执行节点心跳丢失，本次执行结果未知，任务已暂停，未自动重试"));
		operations.reschedule(complete, JobSchedules.PAUSED, job.withState(false, false));
	}

	/**
	 * 普通任务写一条执行中日志；业务托管任务由所属模块记录执行历史，返回 null。
	 * 本节点已领取该任务，同一任务不会并发执行，所以残留的执行中日志只可能来自上次收尾时写入失败，先结束它们。
	 */
	private String startLog(JobDefinition job, String node, Instant scheduledAt) {
		if (handlers.applicationManaged(job.handler())) {
			return null;
		}
		store.failUnfinishedLogs(job, "上次执行结束时结果未能写入日志，结果未知");
		return store.startLog(job, node, scheduledAt.toEpochMilli());
	}

	/**
	 * 日志写入失败不能阻止重新调度，否则任务会一直停在已领取状态，直到被判定为死亡执行。
	 * 失败时再用 failUnfinishedLogs 收尾；仍失败则留给下次执行开始前收尾，本次执行不会重跑。
	 */
	private void record(JobDefinition job, Runnable write) {
		try {
			write.run();
		}
		catch (RuntimeException ex) {
			log.error("任务 {} 执行日志写入失败，继续安排下一次执行", job.id(), ex);
			try {
				store.failUnfinishedLogs(job, "执行已结束，但结果未能写入日志，请检查服务日志");
			}
			catch (RuntimeException again) {
				log.error("任务 {} 未结束的执行日志将在下次执行开始前收尾", job.id(), again);
			}
		}
	}

	private static JobDefinition data(ExecutionComplete complete) {
		return (JobDefinition) complete.getExecution().taskInstance.getData();
	}

	private void finish(JobDefinition job, ExecutionComplete complete, ExecutionOperations<JobDefinition> operations) {
		JobDefinition next = job.withState(job.enabled(), false);
		operations.reschedule(complete, JobSchedules.next(next), next);
	}

	private static String stackTrace(Exception exception) {
		StringWriter buffer = new StringWriter();
		exception.printStackTrace(new PrintWriter(buffer));
		String message = buffer.toString();
		return message.substring(0, Math.min(60000, message.length()));
	}

	private static final class JobExecutionFailure extends RuntimeException {

		private final String logId;

		private final String messages;

		private final String resultJson;

		private JobExecutionFailure(String logId, String messages, String resultJson, Exception cause) {
			super(cause.getMessage(), cause);
			this.logId = logId;
			this.messages = messages;
			this.resultJson = resultJson;
		}

	}

}
