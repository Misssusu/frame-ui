package com.shiwensoft.frame.common.job.model;

public record JobExecutionLog(String id, String jobId, String jobName, String handler, String parameters,
		String triggerType, String status, String node, long scheduledAt, long startedAt, Long finishedAt,
		Long durationMs, String messages, String exception, String resultJson) {
}
