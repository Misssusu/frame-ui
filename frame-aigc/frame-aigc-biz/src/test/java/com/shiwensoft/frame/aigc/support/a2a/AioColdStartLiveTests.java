package com.shiwensoft.frame.aigc.support.a2a;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.config.properties.A2aAgentProperties;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 独立容器验证冷启动及保留能力；不启动 Spring，不调用模型，不使用业务数据卷。 */
@EnabledIfEnvironmentVariable(named = "PIGX_A2A_COLD_START_TEST", matches = "1")
class AioColdStartLiveTests {

	private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

	@Test
	@Timeout(180)
	void startsOpenCodeWithoutBrowserOrVirtualDisplay() throws Exception {
		var properties = new A2aAgentProperties();
		properties.getAio()
			.setImage(System.getenv().getOrDefault("PIGX_AGENT_TEST_IMAGE", properties.getAio().getImage()));
		properties.setRuntimeId("cold-start-test-" + UUID.randomUUID());
		properties.getAio()
			.setDockerEndpoint(System.getenv().getOrDefault("PIGX_AGENT_DOCKER_ENDPOINT", "http://127.0.0.1:2375"));
		var redisson = mock(RedissonClient.class);
		var lock = mock(RLock.class);
		when(redisson.getLock(anyString())).thenReturn(lock);
		when(lock.tryLock()).thenReturn(true);
		when(lock.isHeldByCurrentThread()).thenReturn(true);
		var runtime = new AioAgentRuntime(properties, redisson,
				new AioDockerConfiguration().a2aDockerClient(properties));
		var model = new AiModelEntity();
		model.setModelName("cold-start-probe");
		model.setBaseUrl("http://127.0.0.1:1/v1");
		model.setApiKey("unused-local-test");
		var request = AgentExecutionRequest.builder().scenario(AgentScenario.SUPER_AGENT).model(model).build();
		Path workspace = Path.of("/home/gem", properties.getRuntimeId());
		AioAgentRuntime.Worker worker = null;
		String docker = properties.getAio().getDockerEndpoint();
		try {
			worker = runtime.start(request, workspace);
			var info = call(docker + "/containers/" + worker.name() + "-runtime/json", "GET", null, Map.of());
			String token = info.getJSONObject("Config")
				.getJSONArray("Env")
				.toList(String.class)
				.stream()
				.filter(v -> v.startsWith("SANDBOX_API_KEY="))
				.findFirst()
				.orElseThrow()
				.substring(16);
			String port = info.getJSONObject("NetworkSettings")
				.getJSONObject("Ports")
				.getJSONArray("8080/tcp")
				.getJSONObject(0)
				.getStr("HostPort");
			String host = URI.create(docker).getHost();
			String command = "node -e 'if(6*7!==42)process.exit(1)' && python -c 'assert 6*7==42'"
					+ " && python -c 'from pathlib import Path; "
					+ "rows = [row.split() for name in (\"tcp\", \"tcp6\") for row in (Path(\"/proc/net\") / name).read_text().splitlines()[1:]]; "
					+ "assert not any(row[3] == \"0A\" and int(row[1].split(\":\")[1], 16) in (5900, 6080) for row in rows)'";
			var result = call("http://" + host + ":" + port + "/v1/shell/exec", "POST",
					Map.of("command", command, "async_mode", false), Map.of("X-AIO-API-Key", token));
			assertThat(result.getBool("success")).isTrue();
			assertThat(result.getJSONObject("data").getInt("exit_code")).isZero();
			runtime.uploadFiles(worker, workspace,
					Map.of("outputs/probe.txt", "file-ok".getBytes(StandardCharsets.UTF_8)));
			assertThat(new String(runtime.download(worker, workspace, "probe.txt"), StandardCharsets.UTF_8))
				.isEqualTo("file-ok");
			String stopped = "supervisorctl status | awk '$1 ~ /^(tigervnc|agent-browser|mcp-server-browser|websocat|openbox|jupyter|code-server)$/ {if ($2 != \"STOPPED\") exit 1; n++} END {if(n!=7) exit 1}'";
			var exec = call(
					docker + "/containers/" + worker.name() + "-runtime/exec", "POST", Map.of("User", "0", "Cmd",
							java.util.List.of("sh", "-c", stopped), "AttachStdout", true, "AttachStderr", true),
					Map.of());
			call(docker + "/exec/" + exec.getStr("Id") + "/start", "POST", Map.of("Detach", false, "Tty", false),
					Map.of());
			assertThat(call(docker + "/exec/" + exec.getStr("Id") + "/json", "GET", null, Map.of()).getInt("ExitCode"))
				.isZero();
		}
		finally {
			if (worker != null)
				runtime.stop(worker);
			runtime.close();
			if (worker != null) {
				for (String volume : worker.volumes())
					call(docker + "/volumes/" + volume, "DELETE", null, Map.of());
			}
		}
	}

	private JSONObject call(String url, String method, Object body, Map<String, String> headers) throws Exception {
		var builder = HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(90))
			.header("Content-Type", "application/json");
		headers.forEach(builder::header);
		var response = http.send(builder
			.method(method,
					body == null ? HttpRequest.BodyPublishers.noBody()
							: HttpRequest.BodyPublishers.ofString(JSONUtil.toJsonStr(body)))
			.build(), HttpResponse.BodyHandlers.ofString());
		assertThat(response.statusCode()).isBetween(200, 299);
		return response.body().isBlank() ? new JSONObject() : JSONUtil.parseObj(response.body());
	}

}
