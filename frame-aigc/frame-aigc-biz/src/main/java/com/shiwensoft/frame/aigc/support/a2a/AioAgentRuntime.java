package com.shiwensoft.frame.aigc.support.a2a;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.command.InspectImageResponse;
import com.github.dockerjava.api.exception.DockerException;
import com.github.dockerjava.api.exception.NotFoundException;
import com.github.dockerjava.api.model.Capability;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.Frame;
import com.github.dockerjava.api.model.HostConfig;
import com.github.dockerjava.api.model.Mount;
import com.github.dockerjava.api.model.MountType;
import com.github.dockerjava.api.model.Ports;
import cn.hutool.core.net.URLDecoder;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.config.properties.A2aAgentProperties;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.redisson.api.RedissonClient;
import org.redisson.api.RLock;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Collectors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Docker 管理用户容器生命周期，AIO 提供容器内 Shell 和文件 API。 */
@Slf4j
@Component
class AioAgentRuntime {

	private static final int MAX_DOWNLOAD_BYTES = 50 * 1024 * 1024;

	private static final String OWNER_LABEL = "frame.a2a.owner";

	private final Map<String, Worker> pendingCleanup = new ConcurrentHashMap<>();

	private final java.util.Set<String> startingRuns = ConcurrentHashMap.newKeySet();

	private final Map<String, AioEndpoint> live = new ConcurrentHashMap<>();

	private final Map<String, String> uncertainCreates = new ConcurrentHashMap<>();

	private final ReentrantReadWriteLock lifecycle = new ReentrantReadWriteLock(true);

	private final RLock ownerLock;

	private final java.util.concurrent.ExecutorService ownership = java.util.concurrent.Executors
		.newSingleThreadExecutor(r -> {
			Thread thread = new Thread(r, "a2a-runtime-owner");
			thread.setDaemon(true);
			return thread;
		});

	private final String owner;

	private boolean ownershipAcquired;

	private volatile boolean recovered;

	private volatile boolean closed;

	private final A2aAgentProperties properties;

	private final URI docker;

	private final DockerClient dockerClient;

	private final HttpClient http = HttpClient.newBuilder()
		.version(HttpClient.Version.HTTP_1_1)
		.connectTimeout(Duration.ofSeconds(5))
		.build();

	AioAgentRuntime(A2aAgentProperties properties, RedissonClient redisson, DockerClient dockerClient) {
		this.dockerClient = dockerClient;
		this.properties = properties;
		if (properties.getRuntimeId() == null || properties.getRuntimeId().isBlank()) {
			throw new IllegalArgumentException("Agent runtime-id 不能为空");
		}
		owner = DigestUtil.sha256Hex(properties.getRuntimeId());
		ownerLock = redisson.getLock("frame:a2a:runtime:" + owner);
		docker = URI.create(properties.getAio().getDockerEndpoint());
	}

	/** 只检查 Docker 管理链路，不初始化或回收沙箱资源。 */
	boolean isDockerAvailable() {
		try {
			var response = http.send(
					HttpRequest.newBuilder(docker.resolve("/_ping")).timeout(Duration.ofSeconds(5)).GET().build(),
					HttpResponse.BodyHandlers.ofString());
			return response.statusCode() == 200 && "OK".equals(response.body().trim());
		}
		catch (InterruptedException error) {
			Thread.currentThread().interrupt();
			return false;
		}
		catch (IOException error) {
			return false;
		}
	}

	private record AioEndpoint(URI url, String token, AtomicReference<String> shellSession) {

		private AioEndpoint(URI url, String token) {
			this(url, token, new AtomicReference<>());
		}

		@Override
		public String toString() {
			return url.toString();
		}
	}

	private Map<String, String> labels(String run, String kind) {
		return Map.of("frame.a2a", "true", OWNER_LABEL, owner, "frame.a2a.run", run, "frame.a2a.kind", kind);
	}

	private Map<String, String> filters(Map<String, String> extra) {
		var labels = new LinkedHashMap<>(extra);
		labels.put("frame.a2a", "true");
		labels.put(OWNER_LABEL, owner);
		return labels;
	}

	private boolean owned(Map<String, String> labels, Map<String, String> extra) {
		return labels != null && owner.equals(labels.get(OWNER_LABEL)) && "true".equals(labels.get("frame.a2a"))
				&& extra.entrySet().stream().allMatch(e -> e.getValue().equals(labels.get(e.getKey())));
	}

	private void cleanupOwned(Map<String, String> extra) {
		var filters = filters(extra);
		for (var container : dockerClient.listContainersCmd().withShowAll(true).withLabelFilter(filters).exec()) {
			if (owned(container.getLabels(), extra)) {
				removeContainer(container.getId());
			}
		}
		var volumes = dockerClient.listVolumesCmd()
			.withFilter("label", filters.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toList())
			.exec()
			.getVolumes();
		if (volumes != null) {
			for (var volume : volumes) {
				if (owned(volume.getLabels(), extra) && "logs".equals(volume.getLabels().get("frame.a2a.kind"))) {
					try {
						dockerClient.removeVolumeCmd(volume.getName()).exec();
					}
					catch (NotFoundException ignored) {
						// 已删除的资源视为清理完成。
					}
				}
			}
		}
		for (var network : dockerClient.listNetworksCmd()
			.withFilter("label", filters.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toList())
			.exec()) {
			if (owned(network.getLabels(), extra)) {
				try {
					dockerClient.removeNetworkCmd(network.getId()).exec();
				}
				catch (NotFoundException ignored) {
					// 已删除的资源视为清理完成。
				}
			}
		}
	}

	private void removeContainer(String container) {
		try {
			dockerClient.removeContainerCmd(container).withForce(true).exec();
		}
		catch (NotFoundException ignored) {
			// 已删除的资源视为清理完成。
		}
	}

	private void checkOwnership() throws Exception {
		boolean locked = ownership.submit(() -> {
			if (ownershipAcquired) {
				return ownerLock.isHeldByCurrentThread();
			}
			ownershipAcquired = ownerLock.tryLock();
			return ownershipAcquired;
		}).get();
		if (!locked) {
			throw new IOException("runtime already managed or ownership lost");
		}
	}

	void recover() {
		if (recovered && !closed) {
			try {
				checkOwnership();
				return;
			}
			catch (Exception error) {
				if (error instanceof InterruptedException) {
					Thread.currentThread().interrupt();
				}
				throw new AgentExecutionException("Agent 运行时独占锁已失效，请检查 Redis 连接", null, true);
			}
		}
		lifecycle.writeLock().lock();
		try {
			if (closed) {
				throw new AgentExecutionException("Agent 运行时正在关闭");
			}
			try {
				checkOwnership();
				if (!recovered) {
					cleanupOwned(Map.of());
					recovered = true;
				}
			}
			catch (Exception error) {
				if (error instanceof InterruptedException) {
					Thread.currentThread().interrupt();
				}
				throw new AgentExecutionException("Agent 遗留资源恢复失败，请检查 runtime-id 独占锁及 Redis/AIO/Docker 连接", null, true);
			}

		}
		finally {
			lifecycle.writeLock().unlock();
		}
	}

	void retryCleanup() {
		for (Worker worker : List.copyOf(pendingCleanup.values())) {
			if (startingRuns.contains(worker.name())) {
				continue;
			}
			try {
				stop(worker);
			}
			catch (AgentExecutionException ignored) {
				/* 下轮重试。 */ }
		}
	}

	private String dataVolume(Path workspace) {
		return "frame-a2a-data-" + DigestUtil.sha256Hex(owner + ":" + workspace);
	}

	Worker pendingWorker(Path workspace) {
		return pendingCleanup.values()
			.stream()
			.filter(w -> w.volumes().contains(dataVolume(workspace)))
			.findFirst()
			.orElse(null);
	}

	private Mount mount(String name, Path path, boolean readOnly) {
		return new Mount().withType(MountType.VOLUME)
			.withSource(name)
			.withTarget(path.toString())
			.withReadOnly(readOnly);
	}

	private void createContainer(String image, String run, String kind, List<Mount> mounts, String token,
			Path workspace) {
		var cfg = properties.getAio();
		String name = run + "-" + kind;
		var ports = new Ports();
		List<ExposedPort> exposed = new ArrayList<>();
		if ("runtime".equals(kind)) {
			for (int port : new int[] { 8080, 4096 }) {
				var exposedPort = ExposedPort.tcp(port);
				exposed.add(exposedPort);
				ports.bind(exposedPort, Ports.Binding.bindIp(cfg.getPublishHost()));
			}
		}
		var host = HostConfig.newHostConfig()
			.withMounts(mounts)
			.withNetworkMode(run)
			.withPortBindings(ports)
			.withMemory(cfg.getMemory().toBytes())
			.withNanoCPUs((long) (cfg.getCpus() * 1_000_000_000L))
			.withPidsLimit(512L)
			.withShmSize(512L * 1024 * 1024)
			.withSecurityOpts(List.of("no-new-privileges:true"))
			.withCapDrop(Capability.NET_RAW, Capability.NET_ADMIN, Capability.SYS_ADMIN, Capability.SYS_PTRACE);
		var command = dockerClient.createContainerCmd(image)
			.withName(name)
			.withPlatform(cfg.getPlatform())
			.withLabels(labels(run, kind))
			.withHostConfig(host)
			.withExposedPorts(exposed)
			.withEnv("SANDBOX_API_KEY=" + token, "WORKSPACE=" + workspace);
		if ("init".equals(kind)) {
			// 仅为 Docker exec 提供进程，不启动 AIO、浏览器或 OpenCode。
			command.withUser("0").withEntrypoint("/bin/sleep").withCmd("infinity");
		}
		uncertainCreates.put(run, name);
		try {
			command.exec();
		}
		catch (DockerException error) {
			if (List.of(400, 401, 403, 404, 409, 422).contains(error.getHttpStatus())) {
				uncertainCreates.remove(run);
			}
			throw error;
		}
		uncertainCreates.remove(run);
		dockerClient.startContainerCmd(name).exec();
	}

	private URI endpoint(InspectContainerResponse container, String port) throws Exception {
		var bindings = container.getNetworkSettings().getPorts().getBindings().get(ExposedPort.parse(port));
		if (ArrayUtil.isEmpty(bindings))
			throw new IOException("AIO 未发布所需端口");
		String hostname = properties.getAio().getHost();
		if (hostname == null || hostname.isBlank())
			hostname = docker.getHost();
		return new URI("http", null, hostname, Integer.parseInt(bindings[0].getHostPortSpec()), null, null, null);
	}

	private void startExec(String id, boolean detached) throws Exception {
		try (var callback = new ResultCallback.Adapter<Frame>() {
			@Override
			public void onError(Throwable error) {
				// 默认回调会立即记录异常，先移除可能含配置的响应正文及 cause。
				String detail = error instanceof DockerException dockerError
						? "Docker HTTP " + dockerError.getHttpStatus() : error.getClass().getSimpleName();
				super.onError(new IOException("Docker exec 失败（" + detail + "）"));
			}
		}) {
			dockerClient.execStartCmd(id).withDetach(detached).withTty(false).exec(callback);
			if (!callback.awaitCompletion(properties.getAio().getRequestTimeout().toMillis(),
					java.util.concurrent.TimeUnit.MILLISECONDS)) {
				throw new IOException("Docker exec 执行超时");
			}
		}
	}

	private void awaitAio(AioEndpoint endpoint, String container) throws Exception {
		long deadline = System.nanoTime() + properties.getStartTimeout().toNanos();
		while (System.nanoTime() < deadline) {
			checkContainerRunning(container);
			try {
				shell(endpoint, List.of("true"), Duration.ofSeconds(2));
				return;
			}
			catch (IOException ignored) {
				/* 等待 AIO API。 */ }
			Thread.sleep(200);
		}
		throw new IOException("AIO API 启动超时");
	}

	private void checkContainerRunning(String container) throws Exception {
		if (Thread.currentThread().isInterrupted()) {
			throw new InterruptedException("Agent 启动已取消");
		}
		InspectContainerResponse.ContainerState state;
		try {
			state = dockerClient.inspectContainerCmd(container).exec().getState();
		}
		catch (NotFoundException error) {
			throw new AgentExecutionException("Agent 容器已被删除");
		}
		if (state == null || !Boolean.TRUE.equals(state.getRunning())) {
			throw new AgentExecutionException("Agent 容器已停止");
		}
	}

	private JSONObject aio(AioEndpoint endpoint, String path, HttpRequest.BodyPublisher body, String contentType)
			throws Exception {
		return aio(endpoint, path, body, contentType, properties.getAio().getRequestTimeout());
	}

	private JSONObject aio(AioEndpoint endpoint, String path, HttpRequest.BodyPublisher body, String contentType,
			Duration timeout) throws Exception {
		var response = http.send(HttpRequest.newBuilder(endpoint.url().resolve(path))
			.timeout(timeout)
			.header("X-AIO-API-Key", endpoint.token())
			.header("Content-Type", contentType)
			.POST(body)
			.build(), HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() != 200)
			throw new IOException("AIO HTTP " + response.statusCode());
		var result = JSONUtil.parseObj(response.body());
		if (!Boolean.TRUE.equals(result.getBool("success")))
			throw new IOException("AIO 操作失败");
		return result.getJSONObject("data");
	}

	private static String quote(String value) {
		return "'" + value.replace("'", "'\"'\"'") + "'";
	}

	private void shell(AioEndpoint endpoint, List<String> argv) throws Exception {
		shell(endpoint, argv, properties.getAio().getRequestTimeout());
	}

	private void shell(AioEndpoint endpoint, List<String> argv, Duration timeout) throws Exception {
		String command = argv.stream().map(AioAgentRuntime::quote).collect(Collectors.joining(" "));
		synchronized (endpoint) {
			var body = new LinkedHashMap<String, Object>();
			body.put("command", command);
			body.put("async_mode", false);
			if (endpoint.shellSession().get() != null)
				body.put("id", endpoint.shellSession().get());
			var data = aio(endpoint, "/v1/shell/exec", HttpRequest.BodyPublishers.ofString(JSONUtil.toJsonStr(body)),
					"application/json", timeout);
			if (!Integer.valueOf(0).equals(data.getInt("exit_code")))
				throw new IOException("AIO Shell 执行失败或尚未完成");
			endpoint.shellSession().set(data.getStr("session_id"));
		}
	}

	private long logStartupPhase(String run, String phase, long started) {
		long now = System.nanoTime();
		log.info("AIO 冷启动 run={} phase={} elapsedMs={}", run, phase,
				java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(now - started));
		return now;
	}

	private void initializeMounts(String container, List<Mount> mounts) throws Exception {
		// gem 在正式 AIO 启动时创建；使用与 USER_UID/USER_GID 一致的数字属主。
		// 只调整卷根目录，不递归跟随用户文件中的符号链接。
		var argv = new ArrayList<>(List.of("chown", "1000:1000"));
		mounts.forEach(m -> argv.add(m.getTarget()));
		execRoot(container, argv);
	}

	private void execRoot(String container, List<String> argv) throws Exception {
		String id = dockerClient.execCreateCmd(container)
			.withUser("0")
			.withCmd(argv.toArray(String[]::new))
			.withAttachStdout(true)
			.withAttachStderr(true)
			.exec()
			.getId();
		startExec(id, false);
		var result = dockerClient.inspectExecCmd(id).exec();
		if (Boolean.TRUE.equals(result.isRunning()) || !Long.valueOf(0).equals(result.getExitCodeLong()))
			throw new IOException("AIO 容器初始化命令失败");
	}

	/** 本机缺少沙箱镜像时先拉取，避免新部署手工执行 docker pull。 */
	private InspectImageResponse inspectImage(Consumer<String> progress) throws Exception {
		String image = properties.getAio().getImage();
		try {
			return dockerClient.inspectImageCmd(image).exec();
		}
		catch (NotFoundException missing) {
			log.info("沙箱镜像 {} 不存在，开始拉取", image);
			progress.accept("SANDBOX_PULLING");
			pullImage(image);
			return dockerClient.inspectImageCmd(image).exec();
		}
	}

	/** 拉取进度可能超出 SDK 客户端的 8 MiB 与请求超时上限，故直连 Engine；失败时 Docker 仍返回 200，错误在最后一行。 */
	private void pullImage(String image) throws Exception {
		var aio = properties.getAio();
		// fromImage 不带标签时 Docker 会拉取仓库的全部标签，所以补上 latest；摘要引用原样传递。
		String reference = image.contains("@") || image.substring(image.lastIndexOf('/') + 1).contains(":") ? image
				: image + ":latest";
		var uri = docker.resolve("/images/create?fromImage=" + URLEncoder.encode(reference, StandardCharsets.UTF_8)
				+ "&platform=" + URLEncoder.encode(aio.getPlatform(), StandardCharsets.UTF_8));
		var pending = http.sendAsync(HttpRequest.newBuilder(uri).POST(HttpRequest.BodyPublishers.noBody()).build(),
				HttpResponse.BodyHandlers.fromLineSubscriber(new LastLine(), LastLine::value, null));
		HttpResponse<String> response;
		try {
			// 进度按行到达，响应在拉取结束时才完成，所以超时覆盖整个拉取过程。
			response = pending.get(aio.getPullTimeout().toNanos(), TimeUnit.NANOSECONDS);
		}
		catch (TimeoutException error) {
			throw new AgentExecutionException("沙箱镜像拉取超时，请在 Docker 主机手动拉取 " + image);
		}
		catch (ExecutionException error) {
			throw new AgentExecutionException("沙箱镜像拉取失败，请检查 Docker 连接");
		}
		finally {
			// 超时或中断时断开连接，Docker 随之取消拉取。
			pending.cancel(true);
		}
		String last = response.body();
		if (response.statusCode() != 200 || (JSONUtil.isTypeJSONObject(last) && JSONUtil.parseObj(last).containsKey("error"))) {
			log.warn("沙箱镜像 {} 拉取失败：HTTP {} {}", image, response.statusCode(), last);
			throw new AgentExecutionException("沙箱镜像拉取失败，请检查 Docker 主机能否访问镜像仓库：" + image);
		}
	}

	/** 只保留最后一行非空进度，内存占用与镜像层数和进度行数无关。 */
	private static final class LastLine implements Flow.Subscriber<String> {

		private volatile String last = StrUtil.EMPTY;

		@Override
		public void onSubscribe(Flow.Subscription subscription) {
			subscription.request(Long.MAX_VALUE);
		}

		@Override
		public void onNext(String line) {
			if (StrUtil.isNotBlank(line))
				last = line.trim();
		}

		@Override
		public void onError(Throwable error) {
		}

		@Override
		public void onComplete() {
		}

		String value() {
			return last;
		}

	}

	Worker start(AgentExecutionRequest request, Path workspace) throws Exception {
		return start(request, workspace, phase -> {
		});
	}

	Worker start(AgentExecutionRequest request, Path workspace, Consumer<String> progress) throws Exception {
		recover();
		lifecycle.readLock().lock();
		try {
			if (closed)
				throw new AgentExecutionException("Agent 运行时正在关闭");
			validateWorkspace(workspace);
			if (pendingWorker(workspace) != null)
				throw new AgentExecutionException("当前用户的 Agent 资源仍在清理，请稍后重试", null, true);
			InspectImageResponse imageInfo;
			try {
				imageInfo = inspectImage(progress);
			}
			catch (DockerException error) {
				// SDK 异常可能携带 Docker 响应体，不将其传播到业务接口。
				throw new AgentExecutionException("沙箱镜像检查失败（Docker HTTP " + error.getHttpStatus() + "）");
			}
			var imageLabels = imageInfo.getConfig().getLabels();
			if (Objects.isNull(imageLabels) || !"3".equals(imageLabels.get("com.shiwensoft.sandbox.workspace-tools"))
					|| !"2".equals(imageLabels.get("com.shiwensoft.sandbox.opencode-launcher")))
				throw new AgentExecutionException("沙箱镜像缺少所需的工作区脚本或 OpenCode 启动器，请使用 opencode-fast.9 或兼容镜像");
			String imageId = imageInfo.getId();
			String run = "frame-a2a-" + UUID.randomUUID().toString().replace("-", "");
			String token = UUID.randomUUID() + "-" + UUID.randomUUID();
			String apiToken = UUID.randomUUID() + "-" + UUID.randomUUID();
			List<String> names = new ArrayList<>(List.of(dataVolume(workspace)));
			List<Mount> initMounts = new ArrayList<>(List.of(mount(names.get(0), workspace, false)));
			List<Mount> agentMounts = new ArrayList<>(initMounts);
			Worker pending = new Worker(run, null, token, List.copyOf(names));
			startingRuns.add(run);
			pendingCleanup.put(run, pending);
			long started = System.nanoTime();
			long phaseStarted = started;
			String phase = "创建存储卷";
			try {
				progress.accept("SANDBOX_STORAGE");
				for (int i = 0; i < names.size(); i++)
					dockerClient.createVolumeCmd()
						.withName(names.get(i))
						.withLabels(labels(i == 0 ? "persistent" : run, i == 0 ? "data" : "logs"))
						.exec();
				dockerClient.createNetworkCmd()
					.withName(run)
					.withDriver("bridge")
					.withLabels(labels(run, "network"))
					.withOptions(Map.of("com.docker.network.bridge.enable_icc", "false"))
					.exec();
				phaseStarted = logStartupPhase(run, "存储卷与网络", phaseStarted);
				phase = "启动权限初始化容器";
				progress.accept("SANDBOX_INITIALIZING");
				createContainer(imageId, run, "init", initMounts, apiToken, workspace);
				phase = "初始化工作卷权限";
				initializeMounts(run + "-init", initMounts);
				removeContainer(run + "-init");
				phaseStarted = logStartupPhase(run, "工作卷权限初始化", phaseStarted);
				phase = "等待执行容器 AIO 就绪";
				progress.accept("SANDBOX_STARTING");
				createContainer(imageId, run, "runtime", agentMounts, apiToken, workspace);
				String container = run + "-runtime";
				var info = dockerClient.inspectContainerCmd(container).exec();
				var sandbox = new AioEndpoint(endpoint(info, "8080/tcp"), apiToken);
				phase = "提前启动 OpenCode";
				progress.accept("AGENT_STARTING");
				// 派生镜像在 AIO 初始化期间由普通用户启动 OpenCode；口令只注入该 exec 进程。
				var model = request.getModel();
				String execId = dockerClient.execCreateCmd(container)
					.withUser("1000:1000")
					.withCmd("/usr/local/bin/frame-start-opencode")
					.withEnv(List.of("OPENCODE_SERVER_PASSWORD=" + token, "PIGX_MODEL_API_KEY=" + model.getApiKey(),
							"PIGX_MODEL_NAME=" + model.getModelName(), "PIGX_MODEL_BASE_URL=" + model.getBaseUrl(),
							"PIGX_MODEL_RESPONSE_LIMIT="
									+ (Objects.isNull(model.getResponseLimit()) ? 0 : model.getResponseLimit())))
					.exec()
					.getId();
				startExec(execId, true);
				phase = "等待执行容器 AIO 就绪";
				awaitAio(sandbox, container);
				live.put(run, sandbox);
				phaseStarted = logStartupPhase(run, "AIO 就绪", phaseStarted);
				Worker worker = new Worker(run, endpoint(info, "4096/tcp"), token, List.copyOf(names));
				phase = "等待 OpenCode 就绪";
				awaitReady(worker, execId);
				logStartupPhase(run, "OpenCode 就绪", phaseStarted);
				logStartupPhase(run, "总耗时", started);
				pendingCleanup.remove(run);
				return worker;
			}
			catch (Exception error) {
				boolean interrupted = Thread.interrupted() || error instanceof InterruptedException;
				try {
					stop(pending);
				}
				catch (AgentExecutionException ignored) {
					/* 保留清理记录。 */ }
				if (interrupted)
					Thread.currentThread().interrupt();
				throw new AgentExecutionException("AIO Agent 启动失败（" + phase + "，" + error.getClass().getSimpleName()
						+ "），请检查 Docker 连接、镜像及 AIO API");
			}
			finally {
				startingRuns.remove(run);
			}
		}
		finally {
			lifecycle.readLock().unlock();
		}
	}

	private AioEndpoint sandbox(Worker worker) {
		var result = live.get(worker.name());
		if (result == null)
			throw new AgentExecutionException("Agent 沙箱已回收");
		return result;
	}

	void resetInput(Worker worker, Path workspace) throws Exception {
		shell(sandbox(worker), List.of("node", "/opt/frame/workspace/reset_input.cjs", workspace.toString()));
	}

	/** 输入在内存中准备，通过 AIO 上传；路径仅在容器内使用。 */
	void uploadFiles(Worker worker, Path workspace, Map<String, byte[]> files) throws IOException {
		if (files.isEmpty()) {
			return;
		}
		try {
			var endpoint = sandbox(worker);
			Map<Path, byte[]> targets = new LinkedHashMap<>();
			for (var entry : files.entrySet()) {
				Path relative = Path.of(entry.getKey());
				Path target = workspace.resolve(relative).normalize();
				if (relative.isAbsolute() || !target.startsWith(workspace) || target.equals(workspace)) {
					throw new IOException("上传文件路径超出容器工作区");
				}
				targets.put(target, entry.getValue());
			}
			var prepare = new ArrayList<>(
					List.of("python3", "-I", "/opt/frame/workspace/prepare_upload.py", workspace.toString()));
			targets.keySet().forEach(path -> prepare.add(path.toString()));
			shell(endpoint, prepare);
			for (var entry : targets.entrySet()) {
				uploadFile(endpoint, entry.getKey(), HttpRequest.BodyPublishers.ofByteArray(entry.getValue()));
			}
			var permissions = new ArrayList<>(List.of("chmod", "600", "--"));
			targets.keySet().forEach(path -> permissions.add(path.toString()));
			shell(endpoint, permissions);
		}
		catch (Exception error) {
			if (error instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
			throw new IOException("容器文件上传失败", error);
		}
	}

	/** 在沙箱仍被本次回合独占时枚举独立输出目录，包括回复没有引用的文件。 */
	void archiveOutputs(Worker worker, Path workspace, String runId, BiConsumer<String, byte[]> archive)
			throws Exception {
		UUID.fromString(runId);
		var endpoint = sandbox(worker);
		String manifest = "/tmp/frame-outputs-" + UUID.randomUUID();
		try {
			shell(endpoint, List.of("python3", "-I", "/opt/frame/workspace/list_outputs.py", workspace.toString(), runId,
					manifest));
			String json = new String(readRemoteFile(endpoint, manifest, MAX_DOWNLOAD_BYTES), StandardCharsets.UTF_8);
			for (String relative : JSONUtil.toList(json, String.class)) {
				String path = runId + "/" + relative;
				archive.accept(path, download(worker, workspace, path));
			}
		}
		finally {
			shell(endpoint, List.of("rm", "-f", "--", manifest));
		}
	}

	private byte[] readRemoteFile(AioEndpoint endpoint, String path, int limit) throws Exception {
		var response = http.send(HttpRequest
			.newBuilder(
					endpoint.url().resolve("/v1/file/download?path=" + URLEncoder.encode(path, StandardCharsets.UTF_8)))
			.timeout(properties.getAio().getRequestTimeout())
			.header("X-AIO-API-Key", endpoint.token())
			.GET()
			.build(), HttpResponse.BodyHandlers.ofInputStream());
		try (var input = response.body()) {
			if (response.statusCode() != 200) {
				throw new IOException("文件下载失败");
			}
			byte[] data = input.readNBytes(limit + 1);
			if (data.length > limit) {
				throw new IOException("文件超过 50 MiB 下载限制");
			}
			return data;
		}
	}

	/** 模型生成的链接路径不稳定，原路径失败后按 {@link #downloadCandidates} 的变体重试。 */
	byte[] download(Worker worker, Path workspace, String path) throws Exception {
		IOException failure = null;
		for (String candidate : downloadCandidates(path)) {
			try {
				return snapshot(worker, workspace, candidate);
			}
			catch (IOException error) {
				failure = error;
			}
		}
		throw new IOException("沙箱 outputs 目录中未找到该文件或文件超过 50 MiB，请让 Agent 重新生成下载链接", failure);
	}

	/**
	 * 模型常把链接写成 outputs/x、/agent-files/outputs/x、工作区绝对路径或二次编码；
	 * 依次生成原路径及去掉这些前缀后的候选，越界与符号链接仍由 snapshot.py 拒绝。
	 */
	static Set<String> downloadCandidates(String path) {
		var candidates = new LinkedHashSet<String>();
		String decoded = path.contains("%") ? URLDecoder.decode(path, StandardCharsets.UTF_8, false) : path;
		for (String raw : List.of(path, decoded)) {
			candidates.add(raw);
			String relative = raw.replaceFirst("^(?:.*/)?agent-files/", StrUtil.EMPTY)
				.replaceFirst("^(?:\\./|/)+", StrUtil.EMPTY);
			candidates.add(relative);
			candidates.add(relative.replaceFirst("^(?:.*?/)?outputs/", StrUtil.EMPTY));
		}
		candidates.removeIf(StrUtil::isBlank);
		return candidates;
	}

	/** 仅导出 outputs 内普通文件；通过目录 fd 打开，拒绝路径穿越和符号链接。 */
	private byte[] snapshot(Worker worker, Path workspace, String path) throws Exception {
		String staging = "/tmp/frame-download-" + UUID.randomUUID();
		var endpoint = sandbox(worker);
		try {
			shell(endpoint, List.of("python3", "-I", "/opt/frame/workspace/snapshot.py", workspace.toString(), path,
					staging, String.valueOf(MAX_DOWNLOAD_BYTES)));
			return readRemoteFile(endpoint, staging + "/file", MAX_DOWNLOAD_BYTES);
		}
		finally {
			try {
				shell(endpoint, List.of("rm", "-rf", "--", staging));
			}
			catch (Exception ignored) {
				log.debug("下载临时文件将在容器回收时清理");
			}
		}
	}

	private void uploadFile(AioEndpoint endpoint, Path path, HttpRequest.BodyPublisher content) throws Exception {
		String boundary = "frame" + UUID.randomUUID().toString().replace("-", "");
		var body = HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofString("--" + boundary
				+ "\r\nContent-Disposition: form-data; name=\"path\"\r\n\r\n" + path + "\r\n--" + boundary
				+ "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"upload\"\r\nContent-Type: application/octet-stream\r\n\r\n"),
				content, HttpRequest.BodyPublishers.ofString("\r\n--" + boundary + "--\r\n"));
		aio(endpoint, "/v1/file/upload", body, "multipart/form-data; boundary=" + boundary);
	}

	private void validateWorkspace(Path workspace) {
		if (!workspace.isAbsolute() || !workspace.equals(workspace.normalize())) {
			throw new AgentExecutionException("Agent 容器工作区必须是规范的绝对目录");
		}
	}

	private void awaitReady(Worker worker, String execId) throws Exception {
		HttpClient http = HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(Duration.ofSeconds(2))
			.build();
		long deadline = System.nanoTime() + properties.getStartTimeout().toNanos();
		while (System.nanoTime() < deadline) {
			checkContainerRunning(worker.name() + "-runtime");
			try {
				var request = HttpRequest.newBuilder(worker.url().resolve("/global/health"))
					.timeout(Duration.ofSeconds(2))
					.header("Authorization", OpenCodeAgentClient.authorization(worker.token()))
					.GET()
					.build();
				if (http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 200)
					return;
			}
			catch (IOException ignored) {
				/* 等待 OpenCode 服务就绪。 */ }
			if (!Boolean.TRUE.equals(dockerClient.inspectExecCmd(execId).exec().isRunning()))
				throw new AgentExecutionException("OpenCode 启动进程已退出");
			Thread.sleep(200);
		}
		throw new AgentExecutionException("OpenCode 服务启动超时");
	}

	void stop(Worker worker) {
		lifecycle.readLock().lock();
		try {
			synchronized (worker) {
				pendingCleanup.put(worker.name(), worker);
				try {
					String uncertain = uncertainCreates.get(worker.name());
					if (uncertain != null) {
						// 超时不能视为创建失败；只有观察到对应容器后才释放容量。
						var info = dockerClient.inspectContainerCmd(uncertain).exec();
						if (!owned(info.getConfig().getLabels(), Map.of("frame.a2a.run", worker.name())))
							throw new IOException("尚未确认容器创建结果");
					}
					cleanupOwned(Map.of("frame.a2a.run", worker.name()));
					uncertainCreates.remove(worker.name());
					live.remove(worker.name());
					pendingCleanup.remove(worker.name());
				}
				catch (Exception error) {
					log.warn("清理 AIO 资源失败，将重试: {}", worker.name());
					throw new AgentExecutionException("Agent 资源清理未完成，请稍后重试", null, true);
				}
			}
		}
		finally {
			lifecycle.readLock().unlock();
		}
	}

	@PreDestroy
	void close() throws IOException {
		lifecycle.writeLock().lock();
		try {
			if (closed) {
				return;
			}
			closed = true;
			try {
				ownership.submit(() -> {
					if (ownershipAcquired && ownerLock.isHeldByCurrentThread()) {
						ownerLock.unlock();
					}
				}).get();
			}
			catch (Exception error) {
				throw new IOException("释放 Agent 运行时独占锁失败", error);
			}
			finally {
				ownership.shutdown();
				dockerClient.close();
			}
		}
		finally {
			lifecycle.writeLock().unlock();
		}
	}

	record Worker(String name, URI url, String token, List<String> volumes) {
		@Override
		public String toString() {
			return name;
		}
	}

}
