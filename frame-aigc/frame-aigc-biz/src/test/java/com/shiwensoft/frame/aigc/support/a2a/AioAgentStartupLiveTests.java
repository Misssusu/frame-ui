package com.shiwensoft.frame.aigc.support.a2a;

import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.config.properties.A2aAgentProperties;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 显式运行真实沙箱；模型响应由本机固定夹具提供，不读取业务密钥或操作业务数据卷。 */
@EnabledIfEnvironmentVariable(named = "PIGX_A2A_STARTUP_LIVE_TEST", matches = "1")
class AioAgentStartupLiveTests {

	@Test
	@Timeout(150)
	void startsSandboxAndCompletesConversationWithoutLocalWorkspace() throws Exception {
		var modelServer = HttpServer.create(new InetSocketAddress("0.0.0.0", 0), 0);
		var threads = Executors.newCachedThreadPool();
		modelServer.setExecutor(threads);
		var firstModelRequest = new java.util.concurrent.atomic.AtomicLong();
		modelServer.createContext("/", exchange -> {
			firstModelRequest.compareAndSet(0, System.nanoTime());
			exchange.getRequestBody().readAllBytes();
			if (!"Bearer fixture-key".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
				exchange.sendResponseHeaders(401, -1);
				exchange.close();
				return;
			}
			String response = "data: "
					+ JSONUtil.toJsonStr(Map.of("id", "fixture", "object", "chat.completion.chunk", "created", 1,
							"model", "fixture-model", "choices",
							List.of(Map.of("index", 0, "delta", Map.of("role", "assistant", "content", "startup-ok")))))
					+ "\n\n" + "data: "
					+ JSONUtil.toJsonStr(Map.of("id", "fixture", "object", "chat.completion.chunk", "created", 1,
							"model", "fixture-model", "choices",
							List.of(Map.of("index", 0, "delta", Map.of(), "finish_reason", "stop")), "usage",
							Map.of("prompt_tokens", 1, "completion_tokens", 1, "total_tokens", 2)))
					+ "\n\ndata: [DONE]\n\n";
			exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
			exchange.sendResponseHeaders(200, 0);
			exchange.getResponseBody().write(response.getBytes(StandardCharsets.UTF_8));
			exchange.close();
		});
		modelServer.start();
		var properties = new A2aAgentProperties();
		properties.getAio()
			.setImage(System.getenv().getOrDefault("PIGX_AGENT_TEST_IMAGE", properties.getAio().getImage()));
		properties.setRuntimeId("startup-test-" + UUID.randomUUID());
		var redis = mock(RedissonClient.class);
		var lock = mock(RLock.class);
		when(redis.getLock(anyString())).thenReturn(lock);
		when(lock.tryLock()).thenReturn(true);
		when(lock.isHeldByCurrentThread()).thenReturn(true);
		var runtime = new AioAgentRuntime(properties, redis, new AioDockerConfiguration().a2aDockerClient(properties));
		Path workspace = Path.of("/workspace/startup-test");
		var model = new AiModelEntity();
		model.setModelName("fixture-model");
		model.setBaseUrl("http://host.docker.internal:" + modelServer.getAddress().getPort() + "/v1");
		model.setApiKey("fixture-key");
		var request = AgentExecutionRequest.builder()
			.scenario(AgentScenario.SUPER_AGENT)
			.contextId("startup-test")
			.model(model)
			.build();
		AioAgentRuntime.Worker worker = null;
		try {
			long started = System.nanoTime();
			worker = runtime.start(request, workspace);
			var client = new OpenCodeAgentClient(worker, workspace);
			assertThat(client.prompt("startup-test", "Reply startup-ok", ignored -> {
			})).contains("startup-ok");
			System.out.printf("sandbox-to-first-model-request=%dms%n",
					Duration.ofNanos(firstModelRequest.get() - started).toMillis());
			runtime.uploadFiles(worker, workspace,
					Map.of("outputs/probe.txt", "uploaded".getBytes(StandardCharsets.UTF_8)));
			assertThat(runtime.download(worker, workspace, "probe.txt"))
				.isEqualTo("uploaded".getBytes(StandardCharsets.UTF_8));
			String runId = UUID.randomUUID().toString();
			String report = runId + "/report.txt";
			runtime.uploadFiles(worker, workspace, Map.of("outputs/" + report, new byte[] { 42 }));
			var archive = new java.util.HashMap<String, byte[]>();
			runtime.archiveOutputs(worker, workspace, runId, archive::put);
			assertThat(archive).containsOnlyKeys(report);
			assertThat(archive.get(report)).containsExactly(42);
			var restored = new OpenCodeAgentClient(worker, workspace);
			assertThat(restored.prompt("startup-test", "Continue", ignored -> {
			})).contains("startup-ok");
			restored.forgetConversation("startup-test");
			assertThat(workspace).doesNotExist();
		}
		finally {
			try {
				if (worker != null) {
					runtime.stop(worker);
					var http = HttpClient.newHttpClient();
					for (String volume : worker.volumes()) {
						URI uri = URI.create(properties.getAio().getDockerEndpoint() + "/volumes/" + volume);
						var info = http.send(HttpRequest.newBuilder(uri).GET().build(),
								HttpResponse.BodyHandlers.ofString());
						if (info.statusCode() == 200) {
							assertThat(JSONUtil.parseObj(info.body()).getJSONObject("Labels").getStr("frame.a2a.owner"))
								.isEqualTo(cn.hutool.crypto.digest.DigestUtil.sha256Hex(properties.getRuntimeId()));
							http.send(HttpRequest.newBuilder(uri).DELETE().build(),
									HttpResponse.BodyHandlers.discarding());
						}
					}
				}
			}
			finally {
				runtime.close();
				modelServer.stop(0);
				threads.shutdownNow();
			}
		}
	}

}
