package com.shiwensoft.frame.common.job.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** 每个应用只启用一种任务引擎。DDL 由开发者维护。 */
@Data
@ConfigurationProperties("frame.job")
public class JobProperties {

	/** 注册实例声明任务引擎的元数据键。 */
	public static final String MODE_METADATA = "frame-job-engine";

	/** 注册实例声明本地任务 API 上下文路径的元数据键。 */
	public static final String PATH_METADATA = "frame-job-context-path";

	/** 任务管理页面支持的注册实例引擎。 */
	public static final String DB_SCHEDULER = "db-scheduler";

	/** 共用 schema 的不同服务必须配置不同的调度表，并分别执行对应 DDL。 */
	private String tableName = "frame_job_scheduled_tasks";

	private int threads = 10;

	private Duration pollingInterval = Duration.ofSeconds(5);

	private Duration shutdownMaxWait = Duration.ofSeconds(30);

}
