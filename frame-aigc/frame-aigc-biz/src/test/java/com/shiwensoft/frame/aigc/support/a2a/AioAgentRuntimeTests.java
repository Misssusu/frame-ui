package com.shiwensoft.frame.aigc.support.a2a;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.config.properties.A2aAgentProperties;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.mapper.AiChatRecordMapper;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentAccessContext;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import feign.Request;
import feign.Response;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

class AioAgentRuntimeTests {

	@TempDir
	Path temporary;

	private HttpServer engine;

	private AioAgentRuntime runtime;

	private A2aAgentProperties properties;

	private org.redisson.api.RedissonClient redisson;

	private final Map<String, JSONObject> resources = new java.util.concurrent.ConcurrentHashMap<>();

	private final List<List<JSONObject>> mounts = new ArrayList<>();

	private final List<String> createQueries = new ArrayList<>();

	private final List<String> deleted = new ArrayList<>();

	private final Map<String, JSONObject> volumes = new java.util.concurrent.ConcurrentHashMap<>();

	private final Map<String, JSONObject> networks = new java.util.concurrent.ConcurrentHashMap<>();

	private final Map<String, byte[]> uploadedFiles = new java.util.concurrent.ConcurrentHashMap<>();

	private List<String> launchEnv;

	private final List<JSONObject> commands = new ArrayList<>();

	private java.util.concurrent.ExecutorService httpThreads;

	private java.util.concurrent.CountDownLatch startEntered;

	private java.util.concurrent.CountDownLatch allowStart;

	private volatile boolean failStart;

	private volatile boolean aioNotReady;

	private final java.util.concurrent.CountDownLatch aioProbed = new java.util.concurrent.CountDownLatch(1);

	private JSONObject delayedCreate;

	private volatile boolean failDelete;

	private volatile int pingStatus = 200;

	private volatile String pingBody = "OK";

	private volatile boolean imageMissing;

	private volatile String pullResult = "{\"status\":\"Downloaded newer image\"}";

	private volatile String pullQuery;

	@BeforeEach
	void setup() throws Exception {
		engine = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		engine.createContext("/", this::respond);
		httpThreads = java.util.concurrent.Executors.newCachedThreadPool();
		engine.setExecutor(httpThreads);
		engine.start();
		properties = new A2aAgentProperties();
		redisson = mock(org.redisson.api.RedissonClient.class);
		var locks = new java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.locks.ReentrantLock>();
		when(redisson.getLock(org.mockito.ArgumentMatchers.anyString())).thenAnswer(call -> {
			var lock = locks.computeIfAbsent(call.getArgument(0),
					key -> new java.util.concurrent.locks.ReentrantLock());
			var proxy = mock(org.redisson.api.RLock.class);
			when(proxy.tryLock()).thenAnswer(ignored -> lock.tryLock());
			when(proxy.isHeldByCurrentThread()).thenAnswer(ignored -> lock.isHeldByCurrentThread());
			org.mockito.Mockito.doAnswer(ignored -> {
				lock.unlock();
				return null;
			}).when(proxy).unlock();
			return proxy;
		});
		properties.setStartTimeout(java.time.Duration.ofSeconds(3));
		properties.getAio().setRequestTimeout(java.time.Duration.ofSeconds(3));
		properties.getAio().setDockerEndpoint("http://127.0.0.1:" + engine.getAddress().getPort());
		runtime = new AioAgentRuntime(properties, redisson, new AioDockerConfiguration().a2aDockerClient(properties));
	}

	private void respond(HttpExchange exchange) throws IOException {
		String path = exchange.getRequestURI().getPath().replaceFirst("^/v[0-9]+\\.[0-9]+/", "/");
		String method = exchange.getRequestMethod();
		byte[] body = exchange.getRequestBody().readAllBytes();
		String result = "{}";
		int status = 200;
		if (path.startsWith("/v1/") && exchange.getRequestHeaders().getFirst("Upgrade") != null) {
			// AIO 1.11.0 对 h2c 升级请求会丢失 POST body。
			status = 422;
		}
		else if (path.equals("/_ping")) {
			assertThat(method).isEqualTo("GET");
			status = pingStatus;
			result = pingBody;
		}
		else if (path.equals("/containers/json")) {
			result = JSONUtil.toJsonStr(resources.values()
				.stream()
				.map(resource -> Map.of("Id", resource.getStr("Id", resource.getStr("id", "unknown")), "Labels",
						resource.getJSONObject("Labels"), "State", "running"))
				.toList());
		}
		else if (path.equals("/volumes")) {
			result = JSONUtil.toJsonStr(Map.of("Volumes", volumes.values()));
		}
		else if (path.equals("/networks")) {
			result = JSONUtil.toJsonStr(networks.values());
		}
		else if (path.equals("/volumes/create") || path.equals("/networks/create")) {
			var resource = JSONUtil.parseObj(new String(body, StandardCharsets.UTF_8));
			resource.set("Id", resource.getStr("Name"));
			(path.startsWith("/volumes") ? volumes : networks).putIfAbsent(resource.getStr("Name"), resource);
			status = 201;
		}
		else if (method.equals("DELETE") && (path.startsWith("/volumes/") || path.startsWith("/networks/"))) {
			(path.startsWith("/volumes") ? volumes : networks).remove(path.substring(path.lastIndexOf('/') + 1));
			status = 204;
		}
		else if (path.equals("/images/create")) {
			assertThat(method).isEqualTo("POST");
			pullQuery = exchange.getRequestURI().getQuery();
			imageMissing = pullResult.contains("\"error\"");
			result = pullResult;
		}
		else if (path.startsWith("/images/") && path.endsWith("/json") && imageMissing) {
			status = 404;
			result = "{\"message\":\"No such image\"}";
		}
		else if (path.startsWith("/images/") && path.endsWith("/json")) {
			result = JSONUtil.toJsonStr(Map.of("Id", "sha256:test-image", "Config", Map.of("Labels", Map
				.of("com.shiwensoft.sandbox.workspace-tools", "3", "com.shiwensoft.sandbox.opencode-launcher", "2"))));
		}
		else if (path.equals("/containers/create")) {
			createQueries.add(exchange.getRequestURI().getQuery());
			if (startEntered != null) {
				startEntered.countDown();
				try {
					allowStart.await(3, java.util.concurrent.TimeUnit.SECONDS);
				}
				catch (InterruptedException error) {
					Thread.currentThread().interrupt();
				}
			}
			JSONObject request = JSONUtil.parseObj(new String(body, StandardCharsets.UTF_8));
			assertThat(request.getJSONArray("Env").toList(String.class)).extracting(value -> value.split("=", 2)[0])
				.containsExactly("SANDBOX_API_KEY", "WORKSPACE");
			JSONObject metadata = request.getJSONObject("Labels");
			String id = metadata.getStr("frame.a2a.run") + "-" + metadata.getStr("frame.a2a.kind");
			if ("init".equals(metadata.getStr("frame.a2a.kind"))) {
				assertThat(request.getJSONArray("Entrypoint").toList(String.class)).containsExactly("/bin/sleep");
				assertThat(request.getJSONArray("Cmd").toList(String.class)).containsExactly("infinity");
				assertThat(request.getStr("User")).isEqualTo("0");
				assertThat(request.getJSONObject("ExposedPorts").isEmpty()).isTrue();
			}
			else {
				assertThat(request.getStr("Image")).isEqualTo("sha256:test-image");
			}
			mounts.add(request.getJSONObject("HostConfig").getJSONArray("Mounts").toList(JSONObject.class));
			String apiToken = request.getJSONArray("Env")
				.toList(String.class)
				.stream()
				.filter(v -> v.startsWith("SANDBOX_API_KEY="))
				.findFirst()
				.orElseThrow()
				.substring(16);
			currentApiToken = apiToken;
			JSONObject info = JSONUtil.parseObj(Map.of("Id", id, "Labels", metadata, "Config", request, "State",
					Map.of("Running", true), "NetworkSettings",
					Map.of("Ports", Map.of("8080/tcp", List.of(Map.of("HostPort", "" + engine.getAddress().getPort())),
							"4096/tcp", List.of(Map.of("HostPort", "" + engine.getAddress().getPort()))))));
			resources.put(id, info);
			if (failStart && "runtime".equals(metadata.getStr("frame.a2a.kind"))) {
				status = 500;
				delayedCreate = resources.remove(id);
				result = "{\"message\":\"private-model-key\"}";
			}
			else {
				status = 201;
				result = JSONUtil.toJsonStr(Map.of("Id", id));
			}
		}
		else if (path.startsWith("/containers/") && method.equals("DELETE")) {
			if (failDelete && !path.endsWith("-init"))
				status = 500;
			else {
				String id = path.substring("/containers/".length());
				if (resources.remove(id) != null) {
					deleted.add(id);
					status = 204;
				}
				else
					status = 404;
			}
		}
		else if (path.startsWith("/containers/") && path.endsWith("/json")) {
			String id = path.substring("/containers/".length(), path.length() - 5);
			if (resources.containsKey(id))
				result = resources.get(id).toString();
			else
				status = 404;
		}
		else if (path.startsWith("/containers/") && path.endsWith("/exec")) {
			var input = JSONUtil.parseObj(new String(body, StandardCharsets.UTF_8));
			if (input.getJSONArray("Cmd").contains("/usr/local/bin/frame-start-opencode")) {
				launchEnv = input.getJSONArray("Env").toList(String.class);
			}
			else {
				assertThat(input.getBool("AttachStdout")).isTrue();
				assertThat(input.getBool("AttachStderr")).isTrue();
			}
			result = "{\"Id\":\"exec-1\"}";
		}
		else if (path.equals("/exec/exec-1/json")) {
			result = "{\"Running\":false,\"ExitCode\":0}";
		}
		else if (path.endsWith("/start")) {
			status = 204;
		}
		else if (path.startsWith("/v1/")) {
			if (!java.util.Objects.equals(currentApiToken, exchange.getRequestHeaders().getFirst("X-AIO-API-Key"))) {
				status = 401;
			}
			else if (path.equals("/v1/shell/exec")) {
				var command = JSONUtil.parseObj(new String(body, StandardCharsets.UTF_8));
				commands.add(command);
				if (aioNotReady) {
					status = 503;
					aioProbed.countDown();
				}
				result = JSONUtil.toJsonStr(Map.of("success", true, "data",
						Map.of("status", Boolean.TRUE.equals(command.getBool("async_mode")) ? "running" : "completed",
								"exit_code", 0, "session_id", "sync-session")));
			}
			else if (path.equals("/v1/file/download")) {
				byte[] download = new byte[] { 0, 1, -1, 13, 10 };
				exchange.sendResponseHeaders(200, download.length);
				exchange.getResponseBody().write(download);
				exchange.close();
				return;
			}
			else if (path.equals("/v1/file/upload")) {
				String boundary = exchange.getRequestHeaders().getFirst("Content-Type").split("boundary=")[1];
				String destination = null;
				for (String part : new String(body, StandardCharsets.ISO_8859_1)
					.split(java.util.regex.Pattern.quote("--" + boundary))) {
					int start = part.indexOf("\r\n\r\n");
					if (start < 0)
						continue;
					String headers = part.substring(0, start);
					byte[] bytes = part.substring(start + 4, part.length() - 2).getBytes(StandardCharsets.ISO_8859_1);
					if (headers.contains("name=\"path\""))
						destination = new String(bytes, StandardCharsets.UTF_8);
					else if (headers.contains("name=\"file\"")) {
						int attachments = destination.indexOf("attachments/");
						uploadedFiles.put(attachments >= 0 ? destination.substring(attachments)
								: Path.of(destination).getFileName().toString(), bytes);
					}
				}
				result = "{\"success\":true,\"data\":{}}";
			}
			else
				status = 404;
		}
		else if (!path.equals("/global/health"))
			status = 404;
		exchange.getResponseHeaders().set("Content-Type", "application/json");
		byte[] bytes = result.getBytes(StandardCharsets.UTF_8);
		exchange.sendResponseHeaders(status, status == 204 ? -1 : bytes.length);
		if (status != 204)
			exchange.getResponseBody().write(bytes);
		exchange.close();
	}

	private String currentApiToken;

	@AfterEach
	void cleanup() throws Exception {
		if (runtime != null)
			runtime.close();
		if (engine != null)
			engine.stop(0);
		if (httpThreads != null)
			httpThreads.shutdownNow();
	}

	@Test
	void checksDockerWithoutCreatingResources() {
		assertThat(runtime.isDockerAvailable()).isTrue();
		assertThat(resources).isEmpty();
		assertThat(volumes).isEmpty();
		assertThat(networks).isEmpty();
		assertThat(temporary.resolve(".runtime-owner")).doesNotExist();
	}

	@Test
	void rejectsFailedOrNonDockerPingResponses() {
		pingStatus = 503;
		assertThat(runtime.isDockerAvailable()).isFalse();
		pingStatus = 200;
		pingBody = "not Docker";
		assertThat(runtime.isDockerAvailable()).isFalse();
		engine.stop(0);
		assertThat(runtime.isDockerAvailable()).isFalse();
	}

	@Test
	void pullsMissingSandboxImageBeforeStartup() throws Exception {
		imageMissing = true;
		var phases = new ArrayList<String>();
		var worker = runtime.start(request(), Path.of("/workspace/test-user"), phases::add);
		assertThat(phases).startsWith("SANDBOX_PULLING", "SANDBOX_STORAGE");
		assertThat(pullQuery).contains("fromImage=" + properties.getAio().getImage(), "platform=linux/amd64");
		runtime.stop(worker);
	}

	@Test
	void pullsLatestTagWhenImageHasNoTag() throws Exception {
		imageMissing = true;
		properties.getAio().setImage("registry.example.com:5000/team/sandbox");
		var worker = runtime.start(request(), Path.of("/workspace/test-user"));
		// 不带标签时 Docker 会拉取全部标签。
		assertThat(pullQuery).contains("fromImage=registry.example.com:5000/team/sandbox:latest");
		runtime.stop(worker);
	}

	@Test
	void failedSandboxImagePullCreatesNoResources() {
		imageMissing = true;
		pullResult = "{\"status\":\"Pulling\"}\n{\"errorDetail\":{\"message\":\"denied\"},\"error\":\"denied\"}";
		assertThatThrownBy(() -> runtime.start(request(), Path.of("/workspace/test-user")))
			.isInstanceOf(AgentExecutionException.class)
			.hasMessageContaining("拉取失败");
		assertThat(volumes).isEmpty();
		assertThat(networks).isEmpty();
	}

	@Test
	void uploadsWorkspaceAndPreservesUserVolume() throws Exception {
		Path workspace = Path.of("/workspace/test-user");
		var deepseek = request().getModel();
		deepseek.setModelName("deepseek-flash");
		var phases = new java.util.ArrayList<String>();
		var worker = runtime.start(request().toBuilder().model(deepseek).build(), workspace, phases::add);
		assertThat(phases).containsExactly("SANDBOX_STORAGE", "SANDBOX_INITIALIZING", "SANDBOX_STARTING",
				"AGENT_STARTING");
		assertThat(createQueries).hasSize(2).allSatisfy(query -> assertThat(query).contains("&platform=linux/amd64"));
		assertThat(runtime.download(worker, workspace, "报告.bin")).containsExactly(0, 1, -1, 13, 10);
		assertThat(commands).anyMatch(c -> c.getStr("command").contains("/opt/frame/workspace/snapshot.py"));
		assertThat(commands).anyMatch(c -> c.getStr("command").contains("/tmp/frame-download-"));
		assertThat(launchEnv).contains("PIGX_MODEL_NAME=deepseek-flash", "PIGX_MODEL_BASE_URL=https://model.invalid/v1",
				"PIGX_MODEL_RESPONSE_LIMIT=0");
		runtime.uploadFiles(worker, workspace, Map.of("demo.txt", "demo".getBytes(StandardCharsets.UTF_8)));
		assertThat(workspace).doesNotExist();
		assertThat(uploadedFiles.get("demo.txt")).isEqualTo("demo".getBytes(StandardCharsets.UTF_8));
		assertThat(mounts.get(0).get(0).getBool("ReadOnly")).isFalse();
		assertThat(mounts.get(1).get(0).getBool("ReadOnly")).isFalse();
		assertThat(commands).anyMatch(c -> "sync-session".equals(c.getStr("id")));

		runtime.stop(worker);
		assertThat(deleted).containsExactly(worker.name() + "-init", worker.name() + "-runtime");
		assertThat(volumes).containsOnlyKeys(worker.volumes().get(0));
		assertThat(networks).isEmpty();
		var second = runtime.start(request(), workspace);
		assertThat(second.volumes().get(0)).isEqualTo(worker.volumes().get(0));
		runtime.stop(second);
	}

	@Test
	void downloadCandidatesTolerateCommonModelLinkMistakes() {
		assertThat(AioAgentRuntime.downloadCandidates("报告.xlsx")).containsExactly("报告.xlsx");
		assertThat(AioAgentRuntime.downloadCandidates("outputs/run/报告.xlsx")).containsExactly("outputs/run/报告.xlsx",
				"run/报告.xlsx");
		assertThat(AioAgentRuntime.downloadCandidates("/agent-files/outputs/%E6%8A%A5%E5%91%8A.xlsx"))
			.startsWith("/agent-files/outputs/%E6%8A%A5%E5%91%8A.xlsx")
			.contains("%E6%8A%A5%E5%91%8A.xlsx", "报告.xlsx");
		assertThat(AioAgentRuntime.downloadCandidates("/home/gem/workspace/outputs/a+b.pdf")).contains("a+b.pdf");
		assertThat(AioAgentRuntime.downloadCandidates("./.env")).containsExactly("./.env", ".env");
	}

	@Test
	void uploadsSkillsWithoutCreatingLocalWorkspace() throws Exception {
		var skills = mock(com.shiwensoft.frame.aigc.service.AiSkillsService.class);
		var skill = new com.shiwensoft.frame.aigc.entity.AiSkillsEntity();
		skill.setSkillId(10L);
		skill.setName("review");
		skill.setSkillContent("# Review");
		var file = new com.shiwensoft.frame.aigc.entity.AiSkillsFileEntity();
		file.setFilePath("data.bin");
		byte[] binary = { 0, -1, 2 };
		com.shiwensoft.frame.aigc.support.util.SkillFileContent.encode(file, binary);
		when(skills.getById(10L)).thenReturn(skill);
		when(skills.getSkillFiles(10L)).thenReturn(List.of(file));
		var manager = new AgentWorkspaceManager(skills, runtime);
		Path workspace = manager.createForUser("test-direct-upload");
		var context = new AgentExecutionContext("test-direct-upload", AgentScenario.SUPER_AGENT, workspace);
		var request = request();
		context.worker = runtime.start(request, workspace);
		runtime.resetInput(context.worker, workspace);
		manager.prepareSkills(context, List.of(skill));
		assertThat(workspace).doesNotExist();
		assertThat(uploadedFiles.get("data.bin")).containsExactly(binary);
		assertThat(new String(uploadedFiles.get("SKILL.md"), StandardCharsets.UTF_8)).isEqualTo("# Review");
		runtime.stop(context.worker);
	}

	@Test
	void cancellationDuringStartupReleasesUserAndReaperDoesNotDeleteStartingContainer() throws Exception {
		aioNotReady = true;
		properties.setStartTimeout(java.time.Duration.ofSeconds(90));
		var manager = new AgentContextManager(properties, runtime,
				new AgentWorkspaceManager(mock(com.shiwensoft.frame.aigc.service.AiSkillsService.class), runtime));
		var context = manager.acquire(request(), "cancel-startup");
		var tasks = java.util.concurrent.Executors.newFixedThreadPool(2);
		try {
			var start = tasks.submit(() -> {
				try {
					manager.connect(context, request());
					throw new AssertionError("startup must be cancelled");
				}
				catch (Exception expected) {
					assertThat(context.removed.get()).isTrue();
				}
				finally {
					Thread.interrupted();
					manager.remove(context);
					manager.release(context);
				}
			});
			assertThat(aioProbed.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			manager.maintain();
			assertThat(resources).hasSize(1);
			tasks.submit(() -> manager.removeConversation("test", "cancel-startup"))
				.get(2, java.util.concurrent.TimeUnit.SECONDS);
			start.get(3, java.util.concurrent.TimeUnit.SECONDS);
			assertThat(resources).isEmpty();
			assertThat(runtime.pendingWorker(context.workspace)).isNull();
			assertThat(manager.acquire(request(), "cancel-startup")).isNotSameAs(context);
		}
		finally {
			tasks.shutdownNow();
			manager.shutdown();
		}
	}

	@Test
	void deletedContainerEndsStartupWithoutWaitingForStartTimeout() throws Exception {
		aioNotReady = true;
		properties.setStartTimeout(java.time.Duration.ofSeconds(90));
		var tasks = java.util.concurrent.Executors.newSingleThreadExecutor();
		Path workspace = Path.of("/workspace/deleted-startup");
		try {
			var start = tasks.submit(() -> runtime.start(request(), workspace));
			assertThat(aioProbed.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			resources.clear();
			assertThatThrownBy(() -> start.get(3, java.util.concurrent.TimeUnit.SECONDS))
				.isInstanceOf(java.util.concurrent.ExecutionException.class)
				.hasCauseInstanceOf(AgentExecutionException.class);
			assertThat(runtime.pendingWorker(workspace)).isNull();
			assertThat(networks).isEmpty();
		}
		finally {
			tasks.shutdownNow();
		}
	}

	@Test
	void cleansAmbiguousCreateAndBlocksReuseUntilCleanupSucceedsWithoutLeakingSecrets() throws Exception {
		Path workspace = Files.createDirectory(temporary.resolve("workspace")).toRealPath();
		failStart = true;
		failDelete = true;
		assertThatThrownBy(() -> runtime.start(request(), workspace)).isInstanceOf(AgentExecutionException.class)
			.hasMessageContaining("AIO Agent 启动失败")
			.hasMessageNotContaining("private-model-key");
		assertThat(runtime.pendingWorker(workspace)).isNotNull();
		assertThatThrownBy(() -> runtime.start(request(), workspace)).hasMessageContaining("仍在清理");
		failDelete = false;
		runtime.retryCleanup();
		assertThat(runtime.pendingWorker(workspace)).isNotNull();
		resources.put(delayedCreate.getStr("Id"), delayedCreate);
		runtime.retryCleanup();
		assertThat(runtime.pendingWorker(workspace)).isNull();
		assertThat(resources).isEmpty();
	}

	@Test
	void recoversOnlyOwnedResourcesAfterRestartAndLocksWorkspace() throws Exception {
		runtime.recover();
		var competing = new AioAgentRuntime(properties, redisson,
				new AioDockerConfiguration().a2aDockerClient(properties));
		try {
			assertThatThrownBy(competing::recover).hasMessageContaining("独占锁");
		}
		finally {
			competing.close();
		}
		var foreign = JSONUtil.parseObj(Map.of("id", "foreign", "status", Map.of("state", "Running"), "entrypoint",
				List.of("sleep"), "createdAt", "2026-11-13T00:00:00Z", "Labels",
				Map.of("frame.a2a", "true", "frame.a2a.owner", "foreign")));
		resources.put("foreign", foreign);
		var workspace = Files.createDirectory(temporary.resolve("workspace")).toRealPath();
		var worker = runtime.start(request(), workspace);
		runtime.close();
		runtime = new AioAgentRuntime(properties, redisson, new AioDockerConfiguration().a2aDockerClient(properties));
		runtime.recover();
		assertThat(deleted).containsExactly(worker.name() + "-init", worker.name() + "-runtime");
		assertThat(resources).containsOnlyKeys("foreign");
	}

	@Test
	void coldStartDoesNotBlockOtherUsersOrForcedCleanup() throws Exception {
		runtime.recover();
		Path workspace = Files.createDirectory(temporary.resolve("workspace")).toRealPath();
		startEntered = new java.util.concurrent.CountDownLatch(1);
		allowStart = new java.util.concurrent.CountDownLatch(1);
		var tasks = java.util.concurrent.Executors.newFixedThreadPool(2);
		try {
			var start = tasks.submit(() -> runtime.start(request(), workspace));
			assertThat(startEntered.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			tasks.submit(() -> runtime.stop(new AioAgentRuntime.Worker("other-user", null, "token", List.of("data"))))
				.get(1, java.util.concurrent.TimeUnit.SECONDS);
			allowStart.countDown();
			runtime.stop(start.get(5, java.util.concurrent.TimeUnit.SECONDS));
		}
		finally {
			allowStart.countDown();
			tasks.shutdownNow();
		}
	}

	@Test
	void transfersFrontendSkillAttachmentsAndLaterImagesWithConversationHistory() throws Exception {
		var records = mock(AiChatRecordMapper.class);
		var files = mock(RemoteFileService.class);
		var access = mock(SkillAttachmentAccessContext.class);
		when(access.username()).thenReturn("tester");
		when(access.tenantId()).thenReturn(1L);
		var attachments = new SkillAttachmentWorkspaceService(records, files, access, mock(PromptBuilder.class));
		ChatMessageDTO message = JSONUtil.toBean(
				"""
						{"conversationId":"skill-chat","messageKey":1,"extDetails":{"skillId":"10",
						"files":[{"name":"stored-doc","originalName":"需求.md","url":"/admin/sys-file/oss/file?fileName=stored-doc","size":12}]}}
						""",
				ChatMessageDTO.class);
		AiChatRecordEntity first = attachmentRecord(message);
		when(records.selectById(1L)).thenReturn(first);
		when(records.selectList(any(Wrapper.class))).thenReturn(List.of(first));
		byte[] document = "# 测试需求".getBytes(StandardCharsets.UTF_8);
		when(files.getAuthorizedFile("stored-doc")).thenAnswer(ignored -> fileResponse(document));
		Path workspace = Path.of("/workspace/skill-user");
		var snapshot = attachments.resolve(message);
		var worker = runtime.start(request().toBuilder().attachments(snapshot).build(), workspace);
		attachments.transfer(snapshot, (path, bytes) -> runtime.uploadFiles(worker, workspace, Map.of(path, bytes)));
		try {
			assertThat(uploadedFiles.get("attachments/需求.md")).containsExactly(document);

			message = JSONUtil.toBean(
					"""
							{"conversationId":"skill-chat","messageKey":2,"extDetails":{"skillId":"10",
							"images":[{"name":"stored-image","originalName":"补充.png","url":"/admin/sys-file/oss/file?fileName=stored-image"}]}}
							""",
					ChatMessageDTO.class);
			AiChatRecordEntity second = attachmentRecord(message);
			when(records.selectById(2L)).thenReturn(second);
			when(records.selectList(any(Wrapper.class))).thenReturn(List.of(first, second));
			var imageBuffer = new java.io.ByteArrayOutputStream();
			javax.imageio.ImageIO.write(
					new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_RGB), "png",
					imageBuffer);
			byte[] image = imageBuffer.toByteArray();
			when(files.getAuthorizedFile("stored-image")).thenAnswer(ignored -> fileResponse(image));
			var next = attachments.resolve(message);
			assertThat(next.attachments()).extracting(SkillAttachmentWorkspaceService.Attachment::current)
				.containsExactly(false, true);
			uploadedFiles.clear();
			runtime.resetInput(worker, workspace);
			attachments.transfer(next, (path, bytes) -> runtime.uploadFiles(worker, workspace, Map.of(path, bytes)));
			assertThat(uploadedFiles.get("attachments/需求.md")).containsExactly(document);
			assertThat(uploadedFiles.get("attachments/补充.png")).containsExactly(image);
		}
		finally {
			runtime.stop(worker);
		}
	}

	private AiChatRecordEntity attachmentRecord(ChatMessageDTO message) {
		AiChatRecordEntity record = new AiChatRecordEntity();
		record.setRecordId(message.getMessageKey());
		record.setConversationId(message.getConversationId());
		record.setUsername("tester");
		record.setTenantId(1L);
		record.setExtDetails(JSONUtil.toJsonStr(message.getExtDetails()));
		return record;
	}

	private Response fileResponse(byte[] bytes) {
		return Response.builder()
			.status(200)
			.reason("OK")
			.request(Request.create(Request.HttpMethod.GET, "http://localhost/file", Map.of(), null,
					StandardCharsets.UTF_8))
			.body(bytes)
			.build();
	}

	private AgentExecutionRequest request() {
		AiModelEntity model = new AiModelEntity();
		model.setModelName("fixture-model");
		model.setBaseUrl("https://model.invalid/v1");
		model.setApiKey("secret-fixture-key");
		return AgentExecutionRequest.builder()
			.scenario(AgentScenario.SUPER_AGENT)
			.contextId("test")
			.model(model)
			.build();
	}

}
