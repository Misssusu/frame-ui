package com.shiwensoft.frame.aigc.support.a2a;

import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.config.properties.A2aAgentProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** 按 username 管理容器容量和串行使用；回收沙箱时保留用户数据卷。 */
@Component
@Slf4j
@RequiredArgsConstructor
class AgentContextManager {

	private final A2aAgentProperties properties;

	private final AioAgentRuntime runtime;

	private final AgentWorkspaceManager workspaces;

	private final Map<String, AgentExecutionContext> contexts = new LinkedHashMap<>();

	private final ScheduledExecutorService reaper = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread thread = new Thread(r, "a2a-context-reaper");
		thread.setDaemon(true);
		return thread;
	});

	boolean isDockerAvailable() {
		return runtime.isDockerAvailable();
	}

	@PostConstruct
	void startReaper() {
		reaper.scheduleWithFixedDelay(this::maintain, 0, 1, TimeUnit.MINUTES);
	}

	AgentExecutionContext acquire(AgentExecutionRequest request, String username) throws Exception {
		if (username == null || username.isBlank()) {
			throw new AgentExecutionException("无法确认 Agent 所属用户名");
		}
		runtime.recover();
		String key = userKey(username);
		AgentExecutionContext evicted = null;
		AgentExecutionContext result;
		synchronized (this) {
			AgentExecutionContext existing = contexts.get(key);
			if (existing != null) {
				if (existing.removed.get()) {
					throw new AgentBusyException("当前用户的 Agent 正在取消或清理，请稍后重试");
				}
				if (!existing.active.compareAndSet(false, true)) {
					throw new AgentBusyException("当前用户的 Agent 正在执行任务，请稍后重试");
				}
				existing.scenario = request.getScenario();
				existing.conversationKey = conversationKey(key, request.getScenario(), request.getContextId());
				return existing;
			}
			if (contexts.size() >= properties.getMaxUsers()) {
				evicted = contexts.values()
					.stream()
					.filter(c -> !c.active.get() && !c.removed.get())
					.min(Comparator.comparing(c -> c.lastAccess))
					.orElseThrow(() -> new AgentBusyException("Agent 用户容器容量已满，请稍后重试"));
			}
			if (evicted != null) {
				evicted.removed.set(true);
			}
		}
		if (evicted != null) {
			remove(evicted);
		}
		synchronized (this) {
			if (contexts.containsKey(key) || contexts.size() >= properties.getMaxUsers()) {
				throw new AgentBusyException("Agent 容器正在使用或清理，请稍后重试");
			}
			result = new AgentExecutionContext(key, request.getScenario(), workspaces.createForUser(key));
			result.conversationKey = conversationKey(key, request.getScenario(), request.getContextId());
			contexts.put(key, result);
		}
		return result;
	}

	void replyQuestion(String username, String id, java.util.List<java.util.List<String>> answers) throws Exception {
		AgentExecutionContext context;
		synchronized (this) {
			context = contexts.get(userKey(username));
		}
		if (context == null || context.removed.get() || !context.active.get() || context.client == null)
			throw new AgentExecutionException("当前没有等待回答的任务");
		context.client.replyQuestion(id, answers);
	}

	byte[] download(String username, String path) throws Exception {
		AgentExecutionContext context;
		synchronized (this) {
			context = contexts.get(userKey(username));
			if (context == null || context.removed.get() || context.worker == null) {
				throw new AgentExecutionException("沙箱已回收，请在超级模式中继续会话后重试下载");
			}
			if (!context.active.compareAndSet(false, true)) {
				throw new AgentExecutionException("当前任务正在执行，请完成后重试下载");
			}
		}
		try {
			synchronized (context) {
				return runtime.download(context.worker, context.workspace, path);
			}
		}
		finally {
			release(context);
		}
	}

	void connect(AgentExecutionContext context, AgentExecutionRequest request) throws Exception {
		connect(context, request, phase -> {
		});
	}

	void connect(AgentExecutionContext context, AgentExecutionRequest request, Consumer<String> progress)
			throws Exception {
		String fingerprint = DigestUtil.sha256Hex(JSONUtil.toJsonStr(Map.of("name", request.getModel().getModelName(),
				"baseUrl", request.getModel().getBaseUrl(), "key", request.getModel().getApiKey(), "limit",
				String.valueOf(request.getModel().getResponseLimit()))));
		synchronized (context) {
			if (context.removed.get()) {
				throw new AgentExecutionException("Agent 会话已取消");
			}
			if (context.client != null && fingerprint.equals(context.modelFingerprint)) {
				progress.accept("SANDBOX_REUSING");
				return;
			}
			context.connectingThread = Thread.currentThread();
		}
		try {
			if (context.worker != null) {
				runtime.stop(context.worker);
				context.client = null;
			}
			try {
				context.worker = runtime.start(request, context.workspace, progress);
			}
			catch (Exception error) {
				// 未确认清理完成时保留占用，由回收任务继续重试。
				context.worker = runtime.pendingWorker(context.workspace);
				throw error;
			}
			synchronized (context) {
				if (context.removed.get()) {
					throw new AgentExecutionException("Agent 会话已取消");
				}
				context.client = new OpenCodeAgentClient(context.worker, context.workspace);
				context.modelFingerprint = fingerprint;
			}
		}
		finally {
			synchronized (context) {
				context.connectingThread = null;
			}
		}
	}

	void release(AgentExecutionContext context) {
		synchronized (this) {
			context.lastAccess = Instant.now();
			context.active.set(false);
		}
		if (context.removed.get()) {
			remove(context);
		}
	}

	void finishTurn(AgentExecutionContext context, AgentExecutionRequest request) throws Exception {
		if (request.isCloseAfterTurn() || !request.getScenario().isPersistent()) {
			context.client.forgetConversation(context.conversationKey);
		}
	}

	void removeConversation(String id, String username) {
		if (username == null || username.isBlank()) {
			return;
		}
		AgentExecutionContext context;
		synchronized (this) {
			context = contexts.get(userKey(username));
		}
		if (context != null) {
			String conversation = conversationKey(context.key, AgentScenario.SUPER_AGENT, id);
			synchronized (context) {
				if (context.active.get() && conversation.equals(context.conversationKey)) {
					remove(context);
				}
				else if (context.client != null) {
					context.client.forgetConversation(conversation);
				}
			}
		}
	}

	void remove(AgentExecutionContext context) {
		context.removed.set(true);
		synchronized (context) {
			if (context.connectingThread != null) {
				context.connectingThread.interrupt();
				return;
			}
			if (context.worker != null) {
				try {
					runtime.stop(context.worker);
					context.worker = null;
				}
				catch (Exception error) {
					log.warn("Agent 用户资源清理未完成，保留占用并等待重试: {}", context.key);
					return;
				}
			}
		}
		synchronized (this) {
			// 取消只停止远端执行；上传和 finally 退出前不得复用用户工作区。
			if (!context.active.get()) {
				contexts.remove(context.key, context);
			}
		}
	}

	void maintain() {
		try {
			runtime.recover();
			runtime.retryCleanup();
			ArrayList<AgentExecutionContext> pending;
			synchronized (this) {
				pending = new ArrayList<>(contexts.values().stream().filter(c -> c.removed.get()).toList());
			}
			pending.forEach(this::remove);
			removeExpired();
		}
		catch (Exception error) {
			log.warn("Agent 资源维护失败，下一轮重试（{}）", error.getClass().getSimpleName());
		}
	}

	private void removeExpired() {
		ArrayList<AgentExecutionContext> expired;
		synchronized (this) {
			Instant deadline = Instant.now().minus(properties.getIdleTimeout());
			expired = new ArrayList<>(contexts.values()
				.stream()
				.filter(c -> c.lastAccess.isBefore(deadline) && !c.active.get() && c.removed.compareAndSet(false, true))
				.toList());
		}
		expired.forEach(this::remove);
	}

	static String userKey(String username) {
		return DigestUtil.sha256Hex(username);
	}

	static String conversationKey(String userKey, AgentScenario scenario, String businessId) {
		return DigestUtil.sha256Hex(JSONUtil.toJsonStr(new String[] { userKey, scenario.name(), businessId }));
	}

	@PreDestroy
	void shutdown() {
		reaper.shutdownNow();
		ArrayList<AgentExecutionContext> live;
		synchronized (this) {
			live = new ArrayList<>(contexts.values());
		}
		live.forEach(this::remove);
	}

}
