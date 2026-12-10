package com.shiwensoft.frame.aigc.support.a2a;

import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;

import java.nio.file.Path;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

/** 单个 username 对应的容器、工作区及当前执行会话。 */
final class AgentExecutionContext {

	final String key;

	AgentScenario scenario;

	String conversationKey;

	final Path workspace;

	final AtomicBoolean active = new AtomicBoolean(true);

	final AtomicBoolean removed = new AtomicBoolean();

	volatile Instant lastAccess = Instant.now();

	/** 启动阶段的执行线程，取消时中断网络等待。 */
	volatile Thread connectingThread;

	volatile AioAgentRuntime.Worker worker;

	volatile OpenCodeAgentClient client;

	String modelFingerprint;

	AgentExecutionContext(String key, AgentScenario scenario, Path workspace) {
		this.key = key;
		this.scenario = scenario;
		this.workspace = workspace;
	}

	AiMessageResultDTO.AgentInfo agentInfo(String status, long startedAt, String error) {
		AiMessageResultDTO.AgentInfo info = new AiMessageResultDTO.AgentInfo();
		info.setAgentId("opencode");
		info.setName("OpenCode");
		info.setStatus(status);
		info.setEndTime(System.currentTimeMillis());
		info.setDurationMs(System.currentTimeMillis() - startedAt);
		info.setError(error);
		return info;
	}

}
