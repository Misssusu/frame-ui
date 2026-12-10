package com.shiwensoft.frame.aigc.support.a2a;

/** Agent 执行失败。 */
public class AgentExecutionException extends RuntimeException {

	private final boolean retryable;

	public AgentExecutionException(String message) {
		this(message, null, false);
	}

	public AgentExecutionException(String message, Throwable cause) {
		this(message, cause, false);
	}

	public AgentExecutionException(String message, Throwable cause, boolean retryable) {
		super(message, cause);
		this.retryable = retryable;
	}

	public boolean isRetryable() {
		return retryable;
	}
}
