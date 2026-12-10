package com.shiwensoft.frame.common.job.handler;

import java.time.Instant;

/** 一次执行的业务上下文。日志只收集处理器主动写入的内容，不接管服务控制台。 */
public final class JobContext {

	private static final int MAX_LOG_LENGTH = 60000;

	private final String jobId;

	private final Long tenantId;

	private final String parameters;

	private final Instant scheduledAt;

	private Instant nextExecution;

	public void setNextExecution(Instant nextExecution) {
		this.nextExecution = nextExecution;
	}

	public Instant nextExecution() {
		return nextExecution;
	}

	public Instant scheduledAt() {
		return scheduledAt;
	}

	private final StringBuilder messages = new StringBuilder();

	public JobContext(String jobId, Long tenantId, String parameters, Instant scheduledAt) {
		this.scheduledAt = scheduledAt;
		this.jobId = jobId;
		this.tenantId = tenantId;
		this.parameters = parameters;
	}

	public String jobId() {
		return jobId;
	}

	public Long tenantId() {
		return tenantId;
	}

	public String parameters() {
		return parameters;
	}

	public synchronized void log(String message) {
		String line = Instant.now() + " " + message + "\n";
		int remaining = MAX_LOG_LENGTH - messages.length();
		if (remaining > 0) {
			messages.append(line, 0, Math.min(remaining, line.length()));
		}
	}

	public synchronized String messages() {
		return messages.toString();
	}

}
