package com.shiwensoft.frame.aigc.support.a2a;

/** 尚未取得沙箱，可以安全延迟本次执行。 */
public class AgentBusyException extends AgentExecutionException {

	public AgentBusyException(String message) {
		super(message, null, true);
	}

}
