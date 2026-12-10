package com.shiwensoft.frame.aigc.support.a2a;

import cn.hutool.json.JSONUtil;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OpenCodeAgentClientTests {

	@TempDir
	Path workspace;

	private HttpServer server;

	private final java.util.concurrent.ExecutorService threads = Executors.newCachedThreadPool();

	private final LinkedBlockingQueue<String> events = new LinkedBlockingQueue<>();

	private final CountDownLatch streaming = new CountDownLatch(1);

	private final CountDownLatch entered = new CountDownLatch(1);

	private final CountDownLatch aborted = new CountDownLatch(1);

	private final AtomicInteger creates = new AtomicInteger();

	private volatile boolean slow;

	private volatile boolean askQuestion;
	private final CountDownLatch answered = new CountDownLatch(1);
	private volatile String submittedAnswers;

	private volatile boolean failure;

	private volatile String errorName = "APIError";

	private final CountDownLatch retried = new CountDownLatch(1);

	private volatile boolean deleted;

	private String sessionTitle;

	private volatile boolean streamedBeforeResponse;

	private AioAgentRuntime.Worker worker;

	@BeforeEach
	void setup() throws Exception {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.setExecutor(threads);
		server.createContext("/", this::handle);
		server.start();
		worker = new AioAgentRuntime.Worker("test", URI.create("http://127.0.0.1:" + server.getAddress().getPort()),
				"test-password", List.of());
	}

	private void handle(HttpExchange exchange) throws IOException {
		try {
			if (!OpenCodeAgentClient.authorization("test-password")
				.equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
				respond(exchange, 401, Map.of());
				return;
			}
			String path = exchange.getRequestURI().getPath();
			if (path.equals("/event")) {
				exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
				exchange.sendResponseHeaders(200, 0);
				exchange.getResponseBody()
					.write("data: {\"type\":\"server.connected\"}\n\n".getBytes(StandardCharsets.UTF_8));
				exchange.getResponseBody().flush();
				while (true) {
					String event = events.poll(2, TimeUnit.SECONDS);
					exchange.getResponseBody()
						.write((event == null ? ": keepalive\n\n" : "data: " + event + "\n\n")
							.getBytes(StandardCharsets.UTF_8));
					exchange.getResponseBody().flush();
				}
			}
			else if (path.equals("/session")) {
				if (exchange.getRequestMethod().equals("GET")) {
					respond(exchange, 200, sessionTitle == null || deleted ? List.of()
							: List.of(Map.of("id", "ses_test", "title", sessionTitle)));
				}
				else {
					sessionTitle = JSONUtil.parseObj(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)).getStr("title");
					deleted = false;
					creates.incrementAndGet();
					respond(exchange, 200, Map.of("id", "ses_test"));
				}
			}
			else if (path.equals("/question/que_test/reply")) {
				submittedAnswers = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
				event("question.replied", Map.of("sessionID", "ses_test", "requestID", "que_test", "answers",
						JSONUtil.parseObj(submittedAnswers).getJSONArray("answers")));
				answered.countDown();
				respond(exchange, 200, true);
			}
			else if (path.endsWith("/abort")) {
				aborted.countDown();
				respond(exchange, 200, true);
			}
			else if (path.endsWith("/message")) {
				var input = JSONUtil
					.parseObj(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
				assertThat(input.containsKey("messageID")).isFalse();
				if (askQuestion) {
					var questions = List.of(Map.of("header", "方案", "question", "选择方案", "options",
							List.of(Map.of("label", "A", "description", "方案 A"))));
					event("question.asked", Map.of("id", "que_other", "sessionID", "ses_other", "questions", questions));
					event("question.asked", Map.of("id", "que_test", "sessionID", "ses_test", "questions", questions));
					if (!answered.await(5, TimeUnit.SECONDS)) {
						respond(exchange, 500, Map.of());
						return;
					}
				}
				String parent = "msg_server_generated";
				event("message.updated", Map.of("info",
						Map.of("id", parent, "sessionID", "ses_test", "role", "user")));
				String message = "msg_assistant_" + parent;
				event("message.updated", Map.of("info",
						Map.of("id", message, "sessionID", "ses_test", "role", "assistant", "parentID", parent)));
				var toolUsage = assistantUsage("msg_tool", parent, 244, 229, 0, 11264);
				event("message.updated", Map.of("info", toolUsage));
				event("message.updated", Map.of("info", toolUsage));
				event("message.updated", Map.of("info", assistantUsage("msg_old", "previous", 8, 2, 0, 0)));
				var finalUsage = assistantUsage(message, parent, 515, 353, 48, 11648);
				if (!failure)
					event("message.updated", Map.of("info", assistantUsage(message, parent, 515, 300, 48, 11648)));
				if (failure) {
					event("session.status", Map.of("sessionID", "ses_test", "status", Map.of("type", "retry", "attempt", 2,
							"message", "Rate limited, api_key=private-provider-key", "next", System.currentTimeMillis() + 4000)));
					retried.await(2, TimeUnit.SECONDS);
				}
				event("message.part.updated", Map.of("part", part("user", parent, "text", "do not echo user")));
				event("message.part.updated", Map.of("part", part("thought", message, "reasoning", "thinking")));
				event("message.part.updated", Map.of("part", part("text", message, "text", "hel")));
				event("message.part.delta", Map.of("sessionID", "ses_other", "messageID", message, "partID", "text",
						"field", "text", "delta", "wrong user"));
				event("message.part.delta", Map.of("sessionID", "ses_test", "messageID", message, "partID", "text",
						"field", "text", "delta", "lo"));
				for (String output : List.of("line 1", "line 1\nline 2", "line 1\nline 2")) {
					event("message.part.updated", Map.of("part",
							Map.of("id", "tool", "sessionID", "ses_test", "messageID", message, "type", "tool",
									"callID", "call_1", "tool", "bash", "state",
									Map.of("status", "running", "input", Map.of("command", "true"), "metadata",
											Map.of("output", output)))));
				}
				streamedBeforeResponse = streaming.await(2, TimeUnit.SECONDS);
				var tool = Map.of("id", "tool", "sessionID", "ses_test", "messageID", message, "type", "tool", "callID",
						"call_1", "tool", "bash", "state",
						Map.of("status", "completed", "input", Map.of("command", "true"), "output", "done",
								"metadata", Map.of("output", "truncated preview")));
				event("message.part.updated", Map.of("part", tool));
				entered.countDown();
				if (slow)
					aborted.await(5, TimeUnit.SECONDS);
				var info = failure ? Map.of("error", Map.of("name", errorName, "data", Map.of("statusCode", 401,
						"message", "Incorrect API key: sk-private-provider-key", "responseBody", "private-provider-key")))
						: finalUsage;
				respond(exchange, 200,
						Map.of("info", info, "parts", List.of(part("text", message, "text", "hello"), tool)));
			}
			else if (path.equals("/session/ses_test")) {
				if (exchange.getRequestMethod().equals("DELETE"))
					deleted = true;
				respond(exchange, 200, Map.of("id", "ses_test"));
			}
			else
				respond(exchange, 404, Map.of());
		}
		catch (InterruptedException ignored) {
			Thread.currentThread().interrupt();
		}
		finally {
			exchange.close();
		}
	}

	private Map<String, Object> assistantUsage(String id, String parent, int input, int output, int reasoning, int cached) {
		return Map.of("id", id, "sessionID", "ses_test", "parentID", parent, "role", "assistant",
				"modelID", "deepseek-flash", "time", Map.of("created", 100, "completed", 120),
				"tokens", Map.of("input", input, "output", output, "reasoning", reasoning, "cache",
						Map.of("read", cached, "write", 0), "total", input + output + reasoning + cached));
	}

	private Map<String, String> part(String id, String message, String type, String text) {
		return Map.of("id", id, "messageID", message, "sessionID", "ses_test", "type", type, "text", text);
	}

	private void event(String type, Object properties) {
		events.add(JSONUtil.toJsonStr(Map.of("type", type, "properties", properties)));
	}

	private void respond(HttpExchange exchange, int status, Object body) throws IOException {
		byte[] bytes = JSONUtil.toJsonStr(body).getBytes(StandardCharsets.UTF_8);
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
	}

	@AfterEach
	void close() {
		server.stop(0);
		threads.shutdownNow();
	}

	@Test
	void streamsOnlyCurrentAssistantAndRestoresSessionWithoutRepeatingFinalText() throws Exception {
		workspace = workspace.resolve("container-only");
		var received = new CopyOnWriteArrayList<AgentExecutionEvent>();
		var client = new OpenCodeAgentClient(worker, workspace);
		var usage = new CopyOnWriteArrayList<OpenCodeAgentClient.ModelUsage>();
		String reply = client.prompt("conversation", "prompt", event -> {
			received.add(event);
			if (event.type() == AgentEventType.TOOL_UPDATE && "line 1\nline 2".equals(event.content()))
				streaming.countDown();
		}, usage::add);
		assertThat(usage).containsExactly(
				new OpenCodeAgentClient.ModelUsage("msg_tool", "deepseek-flash", 11508, 229, 11737, 20L),
				new OpenCodeAgentClient.ModelUsage("msg_assistant_msg_server_generated", "deepseek-flash", 12163, 401, 12564, 20L));
		assertThat(reply).isEqualTo("hello");
		assertThat(streamedBeforeResponse).isTrue();
		assertThat(received.stream().filter(e -> e.type() == AgentEventType.TOOL_UPDATE)
			.map(AgentExecutionEvent::content)).containsExactly("line 1", "line 1\nline 2", "done");
		assertThat(received.stream().filter(e -> e.type() == AgentEventType.TOOL_CALL)).hasSize(1);
		assertThat(received.stream()
			.filter(e -> e.type() == AgentEventType.MESSAGE)
			.map(AgentExecutionEvent::content)
			.reduce("", String::concat)).isEqualTo("hello");
		assertThat(received).anyMatch(e -> e.type() == AgentEventType.THOUGHT)
			.anyMatch(e -> e.type() == AgentEventType.TOOL_CALL);
		var restored = new OpenCodeAgentClient(worker, workspace);
		assertThat(restored.prompt("conversation", "continue", e -> {
		})).isEqualTo("hello");
		assertThat(creates.get()).isEqualTo(1);
		restored.forgetConversation("conversation");
		assertThat(deleted).isTrue();
		assertThat(workspace).doesNotExist();
	}

	@Test
	void questionReplyResumesOriginalPromptAndRejectsForeignOrExpiredQuestions() throws Exception {
		askQuestion = true;
		streaming.countDown();
		var received = new CopyOnWriteArrayList<AgentExecutionEvent>();
		var asked = new CountDownLatch(1);
		var client = new OpenCodeAgentClient(worker, workspace);
		var response = threads.submit(() -> client.prompt("conversation", "ask me", event -> {
			received.add(event);
			if (event.type() == AgentEventType.QUESTION) asked.countDown();
		}));
		assertThat(asked.await(3, TimeUnit.SECONDS)).isTrue();
		assertThat(response.isDone()).isFalse();
		var questionEvent = received.stream().filter(e -> e.type() == AgentEventType.QUESTION).findFirst().orElseThrow();
		var dto = new AgentMessageMapper().toDto(questionEvent).getQuestionInfo();
		assertThat(dto.getId()).isEqualTo("que_test");
		assertThat(dto.getQuestions().get(0).getQuestion()).isEqualTo("选择方案");
		assertThatThrownBy(() -> client.replyQuestion("que_other", List.of(List.of("A"))))
			.isInstanceOf(AgentExecutionException.class);
		assertThatThrownBy(() -> client.replyQuestion("que_test", List.of()))
			.isInstanceOf(AgentExecutionException.class);
		client.replyQuestion("que_test", List.of(List.of("A\n补充说明")));
		assertThat(JSONUtil.parseObj(submittedAnswers).getJSONArray("answers").getJSONArray(0).getStr(0))
			.isEqualTo("A\n补充说明");
		assertThat(response.get(5, TimeUnit.SECONDS)).isEqualTo("hello");
		assertThat(creates.get()).isEqualTo(1);
		assertThatThrownBy(() -> client.replyQuestion("que_test", List.of(List.of("A"))))
			.isInstanceOf(AgentExecutionException.class);
	}

	@Test
	void abortsActiveSession() throws Exception {
		slow = true;
		var client = new OpenCodeAgentClient(worker, workspace);
		var result = threads.submit(() -> client.prompt("cancel", "long task", e -> streaming.countDown()));
		assertThat(entered.await(3, TimeUnit.SECONDS)).isTrue();
		client.cancel();
		assertThat(aborted.getCount()).isZero();
		assertThatThrownBy(() -> result.get(3, TimeUnit.SECONDS)).hasCauseInstanceOf(AgentExecutionException.class);
	}

	/** 单独成测，避免上一个客户端遗留的事件订阅与本次订阅争抢同一个事件队列。 */
	@Test
	void exposesOnlyStructuredProviderErrors() throws Exception {
		failure = true;
		streaming.countDown();
		var client = new OpenCodeAgentClient(worker, workspace);
		var usage = new CopyOnWriteArrayList<OpenCodeAgentClient.ModelUsage>();
		var retries = new CopyOnWriteArrayList<AgentExecutionEvent>();
		assertThatThrownBy(() -> client.prompt("failure", "prompt", e -> {
			if (e.type() == AgentEventType.MODEL_RETRY) {
				retries.add(e);
				retried.countDown();
			}
		}, usage::add)).isInstanceOf(AgentExecutionException.class)
			.hasMessage("模型调用失败：模型服务接口错误（HTTP 401）");
		assertThat(usage).extracting(OpenCodeAgentClient.ModelUsage::messageId).containsExactly("msg_tool");
		assertThat(retries).hasSize(1);
		assertThat(retries.get(0).content()).matches("模型调用失败，\\d+ 秒后第 2 次重试");
		var dto = new AgentMessageMapper().toDto(retries.get(0));
		assertThat(dto.getAgentInfo().getPhase()).isEqualTo("MODEL_RETRYING");
		assertThat(dto.getToolInfo().getName()).isEqualTo("MODEL_RETRY");
		assertThat(dto.getToolInfo().getParams()).isEqualTo(retries.get(0).content());
	}

	@Test
	void unknownProviderErrorNameIsNotForwarded() throws Exception {
		failure = true;
		errorName = "sk_live_private_provider_key";
		streaming.countDown();
		retried.countDown();
		var client = new OpenCodeAgentClient(worker, workspace);
		assertThatThrownBy(() -> client.prompt("failure", "prompt", e -> {
		})).isInstanceOf(AgentExecutionException.class)
			.hasMessage("模型调用失败：未知错误（HTTP 401）");
	}

}
