package com.shiwensoft.frame.common.job.model;

import java.io.Serial;
import java.io.Serializable;

/**
 * 仅存于 db-scheduler 的 task_data（序列化格式见 DbJobAutoConfiguration）。新建任务都属于一个租户。
 * <p>
 * 早期版本可以创建 tenantId 为 null 的系统任务，ID 由 {@code UUID.nameUUIDFromBytes} 生成（第 15 个字符为 3），
 * 普通任务 ID 为随机 UUID（第 15 个字符为 4）。这类存量任务仍按原计划执行并正常结束日志。原有权限边界下任何租户都不能修改它们，
 * 当前管理接口也不再展示，所以停用只能由运维在数据库中删除（调度表名按 frame.job.table-name，默认 frame_job_scheduled_tasks）：
 * <pre>
 * -- 1. 列出存量系统任务，可用 frame_job_log 中 tenant_id IS NULL 的 job_id、job_name 核对
 * SELECT task_instance FROM frame_job_scheduled_tasks WHERE task_name = 'frame-job' AND SUBSTRING(task_instance, 15, 1) = '3';
 * -- 2. 逐个删除；picked = FALSE 保证不删除正在执行的实例，删除 0 行时等本次执行结束后重试
 * DELETE FROM frame_job_scheduled_tasks WHERE task_name = 'frame-job' AND task_instance = ? AND picked = FALSE;
 * </pre>
 * 已结束的系统任务日志对租户不可见，需要时可删除：{@code DELETE FROM frame_job_log WHERE tenant_id IS NULL AND status <> 'RUNNING'}。
 */
public record JobDefinition(String id, String serviceName, Long tenantId, String name, String handler,
		String parameters, String cron, String zone, boolean enabled, boolean manualRequested,
		long createdAt) implements Serializable {

	@Serial
	private static final long serialVersionUID = 1L;

	/**
	 * @param request 新的名称、处理器、参数和计划
	 * @return 保留 ID、归属、启停状态和创建时间的新定义
	 */
	public JobDefinition withRequest(JobRequest request) {
		return new JobDefinition(id, serviceName, tenantId, request.name(), request.handler(), request.parameters(),
				request.cron(), request.zone(), enabled, manualRequested, createdAt);
	}

	/**
	 * @param enabled 是否按 Cron 调度
	 * @param manualRequested 是否已手动触发、尚未执行
	 * @return 只改变状态的新定义
	 */
	public JobDefinition withState(boolean enabled, boolean manualRequested) {
		return new JobDefinition(id, serviceName, tenantId, name, handler, parameters, cron, zone, enabled,
				manualRequested, createdAt);
	}

}
