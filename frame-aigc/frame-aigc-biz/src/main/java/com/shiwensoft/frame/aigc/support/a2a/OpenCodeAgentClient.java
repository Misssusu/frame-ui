package com.shiwensoft.frame.aigc.support.a2a;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** OpenCode 1.x HTTP 会话与 SSE 事件适配；对外沿用业务层统一事件契约。 */
final class OpenCodeAgentClient {

	private final URI endpoint;

	private final String authorization;

	private final String directory;

	private final Map<String, String> sessions = new HashMap<>();

	private final HttpClient http = HttpClient.newBuilder()
		.version(HttpClient.Version.HTTP_1_1)
		.connectTimeout(Duration.ofSeconds(5))
		.build();

	private final AtomicBoolean cancelled = new AtomicBoolean();

	private volatile String activeSession;

	private volatile StreamState activeState;

	private volatile CompletableFuture<HttpResponse<String>> activeRequest;

	private volatile InputStream activeEvents;

	OpenCodeAgentClient(AioAgentRuntime.Worker worker, Path workspace) throws IOException {
		endpoint = worker.url();
		authorization = authorization(worker.token());
		directory = workspace.toString();
	}

	static String authorization(String token) {
		return "Basic " + Base64.getEncoder().encodeToString(("opencode:" + token).getBytes(StandardCharsets.UTF_8));
	}

	private HttpRequest request(String method, String path, Object body, Duration timeout) {
		return HttpRequest.newBuilder(endpoint.resolve(path))
			.timeout(timeout)
			.header("Authorization", authorization)
			.header("x-opencode-directory", directory)
			.header("Content-Type", "application/json")
			.method(method,
					body == null ? HttpRequest.BodyPublishers.noBody()
							: HttpRequest.BodyPublishers.ofString(JSONUtil.toJsonStr(body)))
			.build();
	}

	private JSONObject json(String method, String path, Object body) throws Exception {
		var response = http.send(request(method, path, body, Duration.ofSeconds(15)),
				HttpResponse.BodyHandlers.ofString());
		checkStatus(response.statusCode());
		return response.body().startsWith("{") ? JSONUtil.parseObj(response.body()) : new JSONObject();
	}

	private void checkStatus(int status) throws IOException {
		if (status < 200 || status >= 300)
			throw new IOException("OpenCode HTTP " + status);
	}

	private synchronized String session(String conversation) throws Exception {
		String id = sessions.get(conversation);
		if (id == null) {
			id = findSession(conversation);
		}
		if (id != null) {
			var response = http.send(request("GET", "/session/" + id, null, Duration.ofSeconds(15)),
					HttpResponse.BodyHandlers.discarding());
			if (response.statusCode() != 404) {
				checkStatus(response.statusCode());
				sessions.put(conversation, id);
				return id;
			}
		}
		id = json("POST", "/session", Map.of("title", "PIGX " + conversation)).getStr("id");
		if (id == null || !id.matches("ses_[A-Za-z0-9_-]+"))
			throw new IOException("OpenCode 未返回有效会话");
		sessions.put(conversation, id);
		return id;
	}

	/** 映射由 OpenCode 自身持久化，通过固定标题恢复，不依赖后端文件。 */
	private String findSession(String conversation) throws Exception {
		String title = "PIGX " + conversation;
		var response = http.send(request("GET", "/session?search=" + URLEncoder.encode(title, StandardCharsets.UTF_8)
				+ "&limit=100", null, Duration.ofSeconds(15)), HttpResponse.BodyHandlers.ofString());
		checkStatus(response.statusCode());
		for (var saved : JSONUtil.parseArray(response.body()).toList(JSONObject.class)) {
			String id = saved.getStr("id");
			if (title.equals(saved.getStr("title")) && id != null && id.matches("ses_[A-Za-z0-9_-]+")) {
				return id;
			}
		}
		return null;
	}

	synchronized void forgetConversation(String conversation) {
		try {
			String id = sessions.get(conversation);
			if (id == null) {
				id = findSession(conversation);
			}
			if (id == null) {
				return;
			}
			var response = http.send(request("DELETE", "/session/" + id, null, Duration.ofSeconds(15)),
					HttpResponse.BodyHandlers.discarding());
			if (response.statusCode() != 404)
				checkStatus(response.statusCode());
			sessions.remove(conversation);
		}
		catch (Exception error) {
			throw new AgentExecutionException("OpenCode 会话清理失败");
		}
	}

	String prompt(String conversation, String prompt, Consumer<AgentExecutionEvent> consumer) {
		return prompt(conversation, prompt, consumer, ignored -> {});
	}

	record ModelUsage(String messageId, String model, int input, int output, int total, Long durationMs) {}

	String prompt(String conversation, String prompt, Consumer<AgentExecutionEvent> consumer,
			Consumer<ModelUsage> recordUsage) {
		Thread reader = null;
		StreamState state = null;
		try {
			if (cancelled.get())
				throw new IOException("cancelled");
			String session = session(conversation);
			activeSession = session;
			// 消息 ID 由 OpenCode 生成；随机 ID 会破坏其按 ID 判断回合结束的顺序。
			state = new StreamState(session, consumer);
			activeState = state;
			var stream = http.send(request("GET", "/event", null, Duration.ofSeconds(15)),
					HttpResponse.BodyHandlers.ofInputStream());
			activeEvents = stream.body();
			checkStatus(stream.statusCode());
			StreamState current = state;
			InputStream events = activeEvents;
			reader = new Thread(() -> readEvents(events, current), "opencode-events");
			reader.setDaemon(true);
			reader.start();
			var pending = http.sendAsync(request("POST", "/session/" + session + "/message",
					Map.of("parts", List.of(Map.of("type", "text", "text", prompt))),
					Duration.ofHours(1)), HttpResponse.BodyHandlers.ofString());
			activeRequest = pending;
			if (cancelled.get())
				pending.cancel(true);
			var response = pending.get();
			checkStatus(response.statusCode());
			var result = JSONUtil.parseObj(response.body());
			// 完成响应是权威终态；关闭订阅后用完整快照补齐可能晚到的最后一个分片。
			state.closing = true;
			closeEvents();
			reader.join(1000);
			var info = result.getJSONObject("info");
			if (Objects.isNull(info))
				throw new IOException("OpenCode 回合失败");
			state.captureUsage(info);
			if (cancelled.get())
				throw new IOException("cancelled");
			state.modelError(info.getJSONObject("error"));
			if (Objects.nonNull(info.getJSONObject("error")))
				throw new IOException("OpenCode 回合失败");
			state.finish(result);
			if (state.failed)
				throw new IOException("OpenCode 事件流异常");
			return state.answer.toString();
		}
		catch (Exception error) {
			if (error instanceof InterruptedException)
				Thread.currentThread().interrupt();
			// Provider 的错误体、命令和环境变量可能包含凭据，只传播状态码和错误类型组成的摘要。
			if (cancelled.get())
				throw new AgentExecutionException("OpenCode 执行已取消");
			throw new AgentExecutionException(Objects.nonNull(state) && Objects.nonNull(state.modelError)
					? "模型调用失败：" + state.modelError : "OpenCode 执行失败，请检查模型与沙箱服务");
		}
		finally {
			if (state != null)
				state.closing = true;
			closeEvents();
			if (reader != null)
				reader.interrupt();
			activeRequest = null;
			activeSession = null;
			activeState = null;
			if (Objects.nonNull(state))
				state.usageSnapshot().forEach(recordUsage);
		}
	}

	/** 仅接受当前执行已收到的问题，避免跨会话提交和过期请求被 OpenCode 静默忽略。 */
	synchronized void replyQuestion(String id, List<List<String>> answers) throws Exception {
		StreamState state = activeState;
		if (cancelled.get() || state == null || state.closing || id == null || !id.matches("que_[A-Za-z0-9_-]+"))
			throw new AgentExecutionException("问题已失效，请检查当前任务状态");
		JSONObject pending = state.questions.get(id);
		if (pending == null)
			throw new AgentExecutionException("问题已回答或已失效");
		var questions = pending.getJSONArray("questions").toList(JSONObject.class);
		if (answers == null || answers.size() != questions.size())
			throw new AgentExecutionException("请回答所有问题");
		for (int i = 0; i < questions.size(); i++) {
			var values = answers.get(i);
			var question = questions.get(i);
			if (values == null || values.isEmpty() || values.size() > 100
					|| values.stream().anyMatch(v -> v == null || v.isBlank() || v.length() > 10000)
					|| (!question.getBool("multiple", false) && values.size() != 1))
				throw new AgentExecutionException("答案格式无效，请检查选项和补充内容");
			if (!question.getBool("custom", true)) {
				var labels = question.getJSONArray("options").toList(JSONObject.class).stream()
					.map(option -> option.getStr("label")).toList();
				if (!labels.containsAll(values))
					throw new AgentExecutionException("请选择问题提供的选项");
			}
		}
		json("POST", "/question/" + id + "/reply", Map.of("answers", answers));
		state.questions.remove(id, pending);
	}

	private void readEvents(InputStream input, StreamState state) {
		try (var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
			String line;
			StringBuilder data = new StringBuilder();
			while ((line = reader.readLine()) != null) {
				if (line.isEmpty()) {
					if (!data.isEmpty())
						state.accept(JSONUtil.parseObj(data.toString()));
					data.setLength(0);
				}
				else if (line.startsWith("data:")) {
					if (!data.isEmpty())
						data.append('\n');
					data.append(line.substring(5).stripLeading());
				}
			}
			if (!state.closing)
				state.failed = true;
		}
		catch (Exception error) {
			if (!state.closing)
				state.failed = true;
		}
	}

	void cancel() throws Exception {
		cancelled.set(true);
		try {
			String session = activeSession;
			if (session != null)
				json("POST", "/session/" + session + "/abort", Map.of());
		}
		finally {
			var pending = activeRequest;
			if (pending != null)
				pending.cancel(true);
			closeEvents();
		}
	}

	private void closeEvents() {
		InputStream stream = activeEvents;
		activeEvents = null;
		if (stream != null)
			try {
				stream.close();
			}
			catch (IOException ignored) {
				/* 已断开。 */ }
	}

	private static final class StreamState {

		/** OpenCode 已知的模型错误类型及对外说明，未列出的类型统一显示为未知错误。 */
		private static final Map<String, String> MODEL_ERRORS = Map.of("ProviderAuthError", "模型服务认证失败",
				"APIError", "模型服务接口错误", "MessageOutputLengthError", "模型输出超出长度上限", "MessageAbortedError",
				"模型调用已中止", "ContextOverflowError", "对话内容超出模型上下文限制");

		private final String session;

		private String promptMessage;

		private final Consumer<AgentExecutionEvent> consumer;

		private final Map<String, ModelUsage> usage = new LinkedHashMap<>();

		private final Set<String> assistantMessages = new HashSet<>();

		private final Map<String, JSONObject> parts = new HashMap<>();

		private final Map<String, String> text = new HashMap<>();

		private final Map<String, String> toolStates = new HashMap<>();

		private final Map<String, JSONObject> questions = new java.util.concurrent.ConcurrentHashMap<>();

		private final StringBuilder answer = new StringBuilder();

		private volatile boolean failed;

		private volatile String modelError;

		private volatile boolean closing;

		StreamState(String session, Consumer<AgentExecutionEvent> consumer) {
			this.session = session;
			this.consumer = consumer;
		}

		synchronized void accept(JSONObject event) {
			var properties = event.getJSONObject("properties");
			if (properties == null)
				return;
			String type = event.getStr("type", "");
			if (type.startsWith("question.") && session.equals(properties.getStr("sessionID"))) {
				String id = properties.getStr("id", properties.getStr("requestID"));
				if (id == null)
					return;
				if ("question.asked".equals(type)) {
					if (questions.putIfAbsent(id, properties) != null)
						return;
				}
				else if ("question.replied".equals(type) || "question.rejected".equals(type)) {
					questions.remove(id);
				}
				else return;
				JSONObject payload = new JSONObject();
				payload.set("id", id);
				payload.set("status", type.substring("question.".length()));
				payload.set("questions", properties.getJSONArray("questions"));
				consumer.accept(AgentExecutionEvent.of(AgentEventType.QUESTION, payload.toString()));
			}
			else if ("message.updated".equals(type)) {
				var info = properties.getJSONObject("info");
				if (info != null && session.equals(info.getStr("sessionID")) && "user".equals(info.getStr("role"))
						&& promptMessage == null)
					promptMessage = info.getStr("id");
				if (info != null && session.equals(info.getStr("sessionID")) && "assistant".equals(info.getStr("role"))
						&& promptMessage != null && promptMessage.equals(info.getStr("parentID"))) {
					assistantMessages.add(info.getStr("id"));
					captureUsage(info);
					if (Objects.nonNull(info.getJSONObject("error"))) {
						failed = true;
						modelError(info.getJSONObject("error"));
					}
				}
			}
			else if ("message.part.updated".equals(type)) {
				var part = properties.getJSONObject("part");
				if (part != null && session.equals(part.getStr("sessionID"))
						&& assistantMessages.contains(part.getStr("messageID")))
					part(part);
			}
			else if ("message.part.delta".equals(type) && session.equals(properties.getStr("sessionID"))
					&& assistantMessages.contains(properties.getStr("messageID"))
					&& "text".equals(properties.getStr("field"))) {
				var part = parts.get(properties.getStr("partID"));
				if (part != null)
					emitText(part, text.getOrDefault(part.getStr("id"), "") + properties.getStr("delta", ""));
			}
			else if ("session.error".equals(type) && session.equals(properties.getStr("sessionID"))) {
				failed = true;
				modelError(properties.getJSONObject("error"));
			}
			else if ("session.status".equals(type) && session.equals(properties.getStr("sessionID"))) {
				var status = properties.getJSONObject("status");
				if (Objects.nonNull(status) && "retry".equals(status.getStr("type"))) {
					// 重试原因是 Provider 的自由文本，可能夹带凭据或请求内容，只输出等待时间和次数。
					long wait = Math.max(0, (status.getLong("next", 0L) - System.currentTimeMillis()) / 1000);
					consumer.accept(AgentExecutionEvent.of(AgentEventType.MODEL_RETRY,
							StrUtil.format("模型调用失败，{} 秒后第 {} 次重试", wait, status.getInt("attempt", 0))));
				}
			}
			else if ("permission.asked".equals(type) && session.equals(properties.getStr("sessionID"))) {
				consumer.accept(AgentExecutionEvent.of(AgentEventType.PERMISSION, "OpenCode 请求交互授权"));
			}
		}

		/**
		 * OpenCode 错误为 {name, data:{message, statusCode, responseBody}}。name、message 和 responseBody
		 * 都来自外部服务，不直接输出；只把已知的 name 映射为固定说明，其余一律视为未知错误，再附上合法的 HTTP 状态码。
		 */
		void modelError(JSONObject error) {
			if (Objects.isNull(error))
				return;
			var data = error.getJSONObject("data");
			Integer status = Objects.isNull(data) ? null : data.getInt("statusCode");
			String reason = MODEL_ERRORS.getOrDefault(error.getStr("name", StrUtil.EMPTY), "未知错误");
			modelError = Objects.nonNull(status) && status >= 100 && status <= 599 ? reason + "（HTTP " + status + "）"
					: reason;
		}

		/** 同一模型消息会同时出现在 SSE 更新和 HTTP 终态中，以最新用量覆盖旧快照。 */
		synchronized void captureUsage(JSONObject info) {
			String id = info.getStr("id");
			var tokens = info.getJSONObject("tokens");
			if (StrUtil.isBlank(id) || Objects.isNull(tokens) || !"assistant".equals(info.getStr("role"))
					|| !session.equals(info.getStr("sessionID"))
					|| (Objects.nonNull(promptMessage) && !promptMessage.equals(info.getStr("parentID"))))
				return;
			var cache = tokens.getJSONObject("cache");
			int input = tokens.getInt("input", 0);
			if (Objects.nonNull(cache))
				input += cache.getInt("read", 0) + cache.getInt("write", 0);
			int output = tokens.getInt("output", 0) + tokens.getInt("reasoning", 0);
			int total = tokens.getInt("total", input + output);
			if (total <= 0)
				return;
			var time = info.getJSONObject("time");
			Long start = Objects.isNull(time) ? null : time.getLong("created");
			Long end = Objects.isNull(time) ? null : time.getLong("completed");
			Long duration = Objects.isNull(start) || Objects.isNull(end) ? null : Math.max(0L, end - start);
			usage.put(id, new ModelUsage(id, info.getStr("modelID"), input, output, total, duration));
		}

		synchronized List<ModelUsage> usageSnapshot() {
			return List.copyOf(usage.values());
		}

		synchronized void finish(JSONObject result) {
			var values = result.getJSONArray("parts");
			if (values != null)
				for (var part : values.toList(JSONObject.class))
					part(part);
		}

		private void part(JSONObject part) {
			String id = part.getStr("id");
			parts.put(id, part);
			switch (part.getStr("type", "")) {
				case "text", "reasoning" -> emitText(part, part.getStr("text", ""));
				case "tool" -> {
					// 交互问题通过专用事件展示，避免将用户答案作为普通工具日志保存。
					if ("question".equals(part.getStr("tool")))
						return;
					var state = part.getJSONObject("state");
					if (state == null)
						return;
					String signature = state.toString();
					String previous = toolStates.put(id, signature);
					if (signature.equals(previous))
						return;
					String content = state.getStr("output", state.getStr("error", state.getStr("title", "")));
					// OpenCode 将运行中日志放在 metadata；完成后仍以顶层完整输出为准。
					var metadata = state.getJSONObject("metadata");
					if ("running".equals(state.getStr("status")) && metadata != null) {
						String output = metadata.getStr("output", "");
						if (!output.isBlank())
							content = output;
					}
					if (previous == null)
						consumer.accept(AgentExecutionEvent.tool(AgentEventType.TOOL_CALL, part.getStr("callID"),
								part.getStr("tool"), JSONUtil.toJsonStr(state.getJSONObject("input"))));
					if (!content.isBlank())
						consumer.accept(AgentExecutionEvent.tool(AgentEventType.TOOL_UPDATE, part.getStr("callID"),
								part.getStr("tool"), content));
				}
				default -> {
				}
			}
		}

		private void emitText(JSONObject part, String complete) {
			String id = part.getStr("id");
			String previous = text.getOrDefault(id, "");
			if (!complete.startsWith(previous))
				return;
			text.put(id, complete);
			String delta = complete.substring(previous.length());
			if (delta.isEmpty())
				return;
			boolean thought = "reasoning".equals(part.getStr("type"));
			if (!thought)
				answer.append(delta);
			consumer.accept(AgentExecutionEvent.of(thought ? AgentEventType.THOUGHT : AgentEventType.MESSAGE, delta));
		}

	}

}
