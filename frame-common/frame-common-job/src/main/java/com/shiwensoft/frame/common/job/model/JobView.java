package com.shiwensoft.frame.common.job.model;

public record JobView(String id, String name, String handler, String parameters, String cron, String zone,
		boolean enabled, boolean running, Long nextExecution, long createdAt) {

	public static JobView of(JobDefinition job, boolean running, Long nextExecution) {
		return new JobView(job.id(), job.name(), job.handler(), job.parameters(), job.cron(), job.zone(), job.enabled(),
				running, nextExecution, job.createdAt());
	}

}
