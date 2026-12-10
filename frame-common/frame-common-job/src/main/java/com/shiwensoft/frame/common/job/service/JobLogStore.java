package com.shiwensoft.frame.common.job.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.common.job.entity.JobLogEntity;
import com.shiwensoft.frame.common.job.mapper.JobLogMapper;
import com.shiwensoft.frame.common.job.model.JobDefinition;
import com.shiwensoft.frame.common.job.model.JobExecutionLog;
import com.shiwensoft.frame.common.job.model.JobPage;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;

/**
 * 复用 common-data 的 Mapper、分页和租户插件：读写显式带服务名，租户条件由插件按当前上下文追加。
 * 执行回调线程没有租户上下文，插件不追加条件，此时按日志 UUID 或任务 UUID 定位。
 */
public class JobLogStore {

	private final JobLogMapper logs;

	private final String serviceName;

	/**
	 * @param logs 执行日志 Mapper
	 * @param serviceName 当前服务名，即 spring.application.name
	 * @throws IllegalArgumentException 服务名为空白或超过 100 字符
	 */
	public JobLogStore(JobLogMapper logs, String serviceName) {
		if (!StringUtils.hasText(serviceName) || serviceName.length() > 100) {
			throw new IllegalArgumentException("必须配置有效的 spring.application.name（最长 100 字符）");
		}
		this.logs = logs;
		this.serviceName = serviceName;
	}

	/**
	 * @return 当前服务名，日志和任务都按它隔离
	 */
	public String serviceName() {
		return serviceName;
	}

	/**
	 * 写入一条执行中的日志，租户取自任务定义。
	 * @param job 本次执行的任务定义
	 * @param node 执行节点，即调度器名称
	 * @param scheduledAt 计划执行时间，毫秒时间戳
	 * @return 新日志的 UUID
	 */
	public String startLog(JobDefinition job, String node, long scheduledAt) {
		JobLogEntity log = new JobLogEntity();
		log.setId(UUID.randomUUID().toString());
		log.setServiceName(serviceName);
		log.setTenantId(job.tenantId());
		log.setJobId(job.id());
		log.setJobName(job.name());
		log.setHandler(job.handler());
		log.setParameters(job.parameters());
		log.setTriggerType(job.manualRequested() ? "MANUAL" : "CRON");
		log.setStatus("RUNNING");
		log.setNode(node);
		log.setScheduledAt(scheduledAt);
		log.setStartedAt(System.currentTimeMillis());
		logs.insert(log);
		return log.getId();
	}

	/**
	 * 结束一条执行中的日志；日志已结束或不存在时不做任何事。
	 * @param job 本次执行的任务定义
	 * @param logId 日志 UUID；null 表示本次执行未写日志（业务托管任务）
	 * @param status 结束状态，SUCCESS 或 FAILED
	 * @param messages 处理器记录的执行消息，可为 null
	 * @param exception 异常堆栈，可为 null
	 * @param resultJson 处理器结果快照，可为 null
	 */
	public void finishLog(JobDefinition job, String logId, String status, String messages, String exception,
			String resultJson) {
		if (logId == null) {
			return;
		}
		JobLogEntity log = logs
			.selectOne(logQuery().eq(JobLogEntity::getId, logId).eq(JobLogEntity::getStatus, "RUNNING"));
		if (log != null) {
			finish(log, status, messages, exception, resultJson);
		}
	}

	/**
	 * 把该任务所有执行中的日志标记为失败；只应在该任务没有正在执行的实例时调用，例如执行开始前或执行收尾时。
	 * @param job 任务定义
	 * @param message 写入异常字段的失败说明
	 */
	public void failUnfinishedLogs(JobDefinition job, String message) {
		logs.selectList(
				logQuery().eq(JobLogEntity::getJobId, job.id()).eq(JobLogEntity::getStatus, "RUNNING"))
			.forEach(log -> finish(log, "FAILED", null, message, null));
	}

	private void finish(JobLogEntity log, String status, String messages, String exception, String resultJson) {
		long now = System.currentTimeMillis();
		log.setStatus(status);
		log.setFinishedAt(now);
		log.setDurationMs(now - log.getStartedAt());
		log.setMessages(messages);
		log.setException(exception);
		log.setResultJson(resultJson);
		logs.update(log, logQuery().eq(JobLogEntity::getId, log.getId())
			.eq(JobLogEntity::getStatus, "RUNNING"));
	}

	/**
	 * 查询当前服务中本租户普通任务的日志，租户取自当前上下文。
	 * @param jobId 任务 UUID；null 或空白表示不筛选
	 * @param name 任务名称片段；null 或空白表示不筛选
	 * @param status 执行状态；null 或空白表示不筛选
	 * @param current 页码，从 1 开始
	 * @param size 每页条数
	 * @param managedHandlers 业务托管处理器；早期版本为其写过日志，这些历史日志不在此展示
	 * @return 按开始时间倒序排列的日志分页
	 * @throws IllegalArgumentException 分页参数无效
	 */
	public JobPage<JobExecutionLog> logs(String jobId, String name, String status, int current, int size,
			List<String> managedHandlers) {
		var page = logs.selectPage(new Page<>(current, size),
				logQuery().notIn(!managedHandlers.isEmpty(), JobLogEntity::getHandler, managedHandlers)
					.eq(StringUtils.hasText(jobId), JobLogEntity::getJobId, jobId)
					.like(StringUtils.hasText(name), JobLogEntity::getJobName, name)
					.eq(StringUtils.hasText(status), JobLogEntity::getStatus, status)
					.orderByDesc(JobLogEntity::getStartedAt)
					.orderByAsc(JobLogEntity::getId));
		return new JobPage<>(page.getRecords().stream().map(JobLogEntity::toModel).toList(), page.getTotal());
	}

	/**
	 * 删除本租户普通任务的已结束日志，租户取自当前上下文；调用入口必须先校验任务删除权限和租户一致性。
	 * @param id 日志 UUID，不可为 null
	 * @param managedHandlers 业务托管处理器，其历史日志不允许从这里删除
	 * @throws IllegalArgumentException 日志不存在、属于其他租户或业务托管处理器，或仍在执行
	 */
	public void deleteLog(String id, List<String> managedHandlers) {
		if (logs.delete(logQuery().notIn(!managedHandlers.isEmpty(), JobLogEntity::getHandler, managedHandlers)
			.eq(JobLogEntity::getId, id)
			.ne(JobLogEntity::getStatus, "RUNNING")) != 1) {
			throw new IllegalArgumentException("记录不存在或任务尚未结束");
		}
	}

	private LambdaQueryWrapper<JobLogEntity> logQuery() {
		return Wrappers.<JobLogEntity>lambdaQuery().eq(JobLogEntity::getServiceName, serviceName);
	}

}
