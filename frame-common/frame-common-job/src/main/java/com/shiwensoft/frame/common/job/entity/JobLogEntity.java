package com.shiwensoft.frame.common.job.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.shiwensoft.frame.common.core.util.TenantTable;
import com.shiwensoft.frame.common.job.model.JobExecutionLog;
import lombok.Data;

/** 业务主键包含 service_name；租户隔离交给 MyBatis-Plus 租户插件。 */
@Data
@TenantTable
@TableName("frame_job_log")
public class JobLogEntity {

	@TableId(type = IdType.INPUT)
	private String id;

	private String serviceName;

	private Long tenantId;

	private String jobId;

	private String jobName;

	private String handler;

	@TableField(updateStrategy = FieldStrategy.ALWAYS)
	private String parameters;

	private String triggerType;

	private String status;

	private String node;

	private Long scheduledAt;

	private Long startedAt;

	private Long finishedAt;

	private Long durationMs;

	@TableField(updateStrategy = FieldStrategy.ALWAYS)
	private String messages;

	@TableField(updateStrategy = FieldStrategy.ALWAYS)
	private String exception;

	@TableField(updateStrategy = FieldStrategy.ALWAYS)
	private String resultJson;

	public JobExecutionLog toModel() {
		return new JobExecutionLog(id, jobId, jobName, handler, parameters, triggerType, status, node, scheduledAt,
				startedAt, finishedAt, durationMs, messages, exception, resultJson);
	}

}
