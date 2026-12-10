package com.shiwensoft.frame.aigc.support.a2a;

import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.config.properties.A2aAgentProperties;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** 显式开启的真实 AIO/OpenCode 测试；不启动 Spring，不使用运行中后端的工作目录。 */
@EnabledIfEnvironmentVariable(named = "PIGX_A2A_LIVE_TEST", matches = "1")
class AgentMultiUserLiveTests {

	@TempDir
	Path root;

	@Test
	@Timeout(180)
	void isolatesTwoUsersAndReusesOnlyReleasedUserContainer() throws Exception {
		var properties = new A2aAgentProperties();
		properties.setRuntimeId("live-" + java.util.UUID.randomUUID());
		properties.setMaxUsers(2);
		properties.getAio().setDockerEndpoint(System.getenv("PIGX_AGENT_DOCKER_ENDPOINT"));
		properties.getAio().setHost(System.getenv("PIGX_AGENT_AIO_HOST"));
		var model = JSONUtil.toBean(Files.readString(Path.of(System.getenv("PIGX_A2A_LIVE_MODEL_FILE"))),
				AiModelEntity.class);
		var redisConfig = new org.redisson.config.Config();
		redisConfig.useSingleServer().setAddress(System.getenv("PIGX_A2A_LIVE_REDIS_URL"));
		var redisson = org.redisson.Redisson.create(redisConfig);
		var runtime = new AioAgentRuntime(properties, redisson,
				new AioDockerConfiguration().a2aDockerClient(properties));
		var manager = new AgentContextManager(properties, runtime,
				new AgentWorkspaceManager(mock(AiSkillsService.class), runtime));
		List<AioAgentRuntime.Worker> workers = new ArrayList<>();
		try {
			var requestA = request("live-a", model);
			var requestB = request("live-b", model);
			var a = manager.acquire(requestA, "a2a-live-alice");
			var b = manager.acquire(requestB, "a2a-live-bob");
			assertThat(a.workspace).isNotEqualTo(b.workspace);
			assertThatThrownBy(() -> manager.acquire(request("other-chat", model), "a2a-live-alice"))
				.isInstanceOf(AgentExecutionException.class)
				.hasMessageContaining("当前用户的 Agent 正在执行任务");
			assertThatThrownBy(() -> manager.acquire(request("capacity", model), "a2a-live-third"))
				.isInstanceOf(AgentExecutionException.class)
				.hasMessageContaining("容量已满");

			// 覆盖真实业务技能目录的文件量，防止逐文件 Shell 操作导致初始化超时。
			manager.connect(a, requestA);
			var uploads = new java.util.LinkedHashMap<String, byte[]>();
			for (int i = 0; i < 240; i++) {
				uploads.put("attachments/sync-probe/part-" + i + ".txt",
						("sandbox upload " + i).getBytes(java.nio.charset.StandardCharsets.UTF_8));
			}
			runtime.uploadFiles(a.worker, a.workspace, uploads);
			workers.add(a.worker);
			manager.connect(b, requestB);
			workers.add(b.worker);
			assertThat(a.worker.name()).isNotEqualTo(b.worker.name());
			assertThat(a.worker.volumes()).doesNotContainAnyElementsOf(b.worker.volumes());
			assertThat(a.worker.token().equals(b.worker.token())).isFalse();
			String owner = cn.hutool.crypto.digest.DigestUtil.sha256Hex(properties.getRuntimeId());
			assertThat(crossToken(a.worker, b.worker.token())).isEqualTo(401);
			assertThat(crossToken(b.worker, a.worker.token())).isEqualTo(401);

			var gate = new CountDownLatch(1);
			String answerA;
			String answerB;
			long started = System.currentTimeMillis();
			var executor = Executors.newFixedThreadPool(2);
			try {
				var first = executor.submit(() -> {
					gate.await();
					return prompt(a, "CURRENT_A2A_ALICE");
				});
				var second = executor.submit(() -> {
					gate.await();
					return prompt(b, "CURRENT_A2A_BOB");
				});
				gate.countDown();
				answerA = first.get(90, TimeUnit.SECONDS);
				answerB = second.get(90, TimeUnit.SECONDS);
			}
			finally {
				executor.shutdownNow();
			}
			assertThat(answerA.trim()).isEqualTo("CURRENT_A2A_ALICE");
			assertThat(answerB.trim()).isEqualTo("CURRENT_A2A_BOB");
			String previousConversation = a.conversationKey;
			manager.release(a);
			manager.release(b);
			var next = request("another-chat", model);
			var reused = manager.acquire(next, "a2a-live-alice");
			manager.connect(reused, next);
			assertThat(reused).isSameAs(a);
			assertThat(reused.worker).isSameAs(workers.get(0));
			assertThat(reused.conversationKey).isNotEqualTo(previousConversation);
			manager.release(reused);

			manager.remove(a);
			var resumed = manager.acquire(requestA, "a2a-live-alice");
			manager.connect(resumed, requestA);
			workers.add(resumed.worker);
			assertThat(resumed.worker.name()).isNotEqualTo(workers.get(0).name());
			assertThat(resumed.worker.volumes().get(0)).isEqualTo(workers.get(0).volumes().get(0));
			StringBuilder restoredAnswer = new StringBuilder();
			resumed.client.prompt(resumed.conversationKey, "只回复我在这个会话上一条消息要求你回复的标记，不添加其他内容。", event -> {
				if (event.type() == AgentEventType.MESSAGE)
					restoredAnswer.append(event.content());
			});
			assertThat(restoredAnswer.toString().trim()).isEqualTo("CURRENT_A2A_ALICE");
			manager.release(resumed);

			Path evidence = Path.of("target/a2a-live-evidence.json");
			Files.writeString(evidence,
					JSONUtil.toJsonPrettyStr(Map.of("owner", owner, "containers",
							workers.stream().map(AioAgentRuntime.Worker::name).toList(), "volumes",
							workers.stream().map(AioAgentRuntime.Worker::volumes).toList(), "answers",
							List.of(answerA, answerB), "durationMs", System.currentTimeMillis() - started,
							"sameUserBusyRejected", true, "capacityRejected", true, "crossTokenRejected", true,
							"userContainerReused", true, "conversationKeyChangedAndRestoredAfterRecycle", true)));
		}
		finally {
			// 仅回收本测试创建的资源；工作目录和 owner 与运行中后端完全独立。
			manager.shutdown();
			try {
				for (var worker : workers) {
					runtime.stop(worker);
				}
			}
			finally {
				runtime.close();
				redisson.shutdown();
			}
		}
	}

	private AgentExecutionRequest request(String id, AiModelEntity model) {
		return AgentExecutionRequest.builder().scenario(AgentScenario.SUPER_AGENT).contextId(id).model(model).build();
	}

	private String prompt(AgentExecutionContext context, String marker) {
		StringBuilder messages = new StringBuilder();
		context.client.prompt(context.conversationKey, "只回复 " + marker + "，不要调用工具，不读取或修改文件。", event -> {
			if (event.type() == AgentEventType.MESSAGE && event.content() != null) {
				messages.append(event.content());
			}
		});
		return messages.toString();
	}

	private int crossToken(AioAgentRuntime.Worker worker, String otherToken) throws Exception {
		return HttpClient.newHttpClient()
			.send(HttpRequest.newBuilder(worker.url().resolve("/session"))
				.timeout(Duration.ofSeconds(10))
				.header("Authorization", OpenCodeAgentClient.authorization(otherToken))
				.header("Content-Type", "application/json")
				.GET()
				.build(), HttpResponse.BodyHandlers.discarding())
			.statusCode();
	}

}
