package com.shiwensoft.frame.admin.controller;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.admin.service.JobServiceDirectory;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import com.shiwensoft.frame.common.core.constant.SecurityConstants;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.job.model.JobRequest;
import com.shiwensoft.frame.common.job.properties.JobProperties;
import com.shiwensoft.frame.common.job.web.JobController;
import com.shiwensoft.frame.common.job.service.JobManagementService;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * 通过 UPMS 管理当前租户的任务；本地执行器直接调用，其他执行器根据注册目录转发。
 * 除 {@link #services()} 外，每个接口都对应执行器 {@link JobController} 的同名接口。
 */
@RestController
@RequestMapping("/job-manager/services")
@Tag(name = "任务管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class SysJobController {

	private final JobManagementService localJobs;

	private final JobServiceDirectory directory;

	private final RestClient remote;

	/**
	 * 根据部署方式接入本地执行器和服务目录。
	 * @param jobs 可选的本地任务管理服务
	 * @param directory 任务服务目录
	 */
	public SysJobController(ObjectProvider<JobManagementService> jobs, JobServiceDirectory directory) {
		this.localJobs = jobs.getIfAvailable();
		this.directory = directory;
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
		factory.setReadTimeout(Duration.ofSeconds(15));
		this.remote = RestClient.builder().requestFactory(factory).build();
	}

	/**
	 * 列出当前可管理的在线任务服务。
	 * @return 去重并按名称排序的服务名列表，成功且无服务时为空列表
	 * @throws AccessDeniedException 用户未登录或缺少租户身份
	 * @throws ResponseStatusException 无法查询注册中心
	 */
	@Operation(summary = "查询在线任务服务")
	@GetMapping
	@HasPermission("job_sys_job_view")
	public R<?> services() {
		// 只校验调用者是已登录的租户用户；服务列表本身不区分租户。
		JobManagementService.currentTenantId();
		return R.ok(directory.services());
	}

	/**
	 * 查询可用于普通任务的处理器。
	 * @param serviceId 目录中已启用任务调度的服务名
	 * @return 处理器列表
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 */
	@Operation(summary = "查询可用于普通任务的处理器")
	@GetMapping("/{serviceId}/handlers")
	@HasPermission("job_sys_job_view")
	public R<?> handlers(@PathVariable String serviceId) {
		return invoke(serviceId, HttpMethod.GET, "/handlers", Map.of(), null, JobManagementService::handlers);
	}

	/**
	 * 分页查询本租户的普通任务。
	 * @param serviceId 目录中已启用任务调度的服务名
	 * @param name 名称筛选，空串表示全部
	 * @param enabled 启用状态，null 表示全部
	 * @param current 页码，从 1 开始
	 * @param size 每页条数，取值 1 到 100
	 * @return 任务分页
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 分页条件无效
	 */
	@Operation(summary = "分页查询本租户的任务")
	@GetMapping("/{serviceId}/tasks")
	@HasPermission("job_sys_job_view")
	public R<?> tasks(@PathVariable String serviceId, @RequestParam(defaultValue = "") String name,
			@RequestParam(required = false) Boolean enabled, @RequestParam(defaultValue = "1") int current,
			@RequestParam(defaultValue = "20") int size) {
		Map<String, Object> params = new LinkedHashMap<>(Map.of("name", name, "current", current, "size", size));
		if (Objects.nonNull(enabled)) {
			params.put("enabled", enabled);
		}
		return invoke(serviceId, HttpMethod.GET, "/tasks", params, null,
				jobs -> jobs.tasks(name, enabled, current, size));
	}

	/**
	 * 创建暂停状态的普通任务。
	 * @param serviceId 目录中已启用任务调度的服务名
	 * @param request 通过校验的任务定义
	 * @return 新任务
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 */
	@Operation(summary = "创建暂停状态的普通任务")
	@SysLog("创建暂停状态的普通任务")
	@PostMapping("/{serviceId}/tasks")
	@HasPermission("job_sys_job_add")
	public R<?> create(@PathVariable String serviceId, @Valid @RequestBody JobRequest request) {
		return invoke(serviceId, HttpMethod.POST, "/tasks", Map.of(), request, jobs -> jobs.create(request));
	}

	/**
	 * 修改普通任务的计划和参数。
	 * @param serviceId 目录中已启用任务调度的服务名
	 * @param id 任务 UUID
	 * @param request 通过校验的任务定义
	 * @return 更新后的任务
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	@Operation(summary = "修改普通任务的计划和参数")
	@SysLog("修改普通任务的计划和参数")
	@PutMapping("/{serviceId}/tasks/{id}")
	@HasPermission("job_sys_job_edit")
	public R<?> update(@PathVariable String serviceId, @PathVariable String id,
			@Valid @RequestBody JobRequest request) {
		return invoke(serviceId, HttpMethod.PUT, "/tasks/" + id, Map.of(), request, jobs -> jobs.update(id, request));
	}

	/**
	 * 删除普通任务。
	 * @param serviceId 目录中已启用任务调度的服务名
	 * @param id 任务 UUID
	 * @return 删除结果
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	@Operation(summary = "删除普通任务")
	@SysLog("删除普通任务")
	@DeleteMapping("/{serviceId}/tasks/{id}")
	@HasPermission("job_sys_job_del")
	public R<?> delete(@PathVariable String serviceId, @PathVariable String id) {
		return invoke(serviceId, HttpMethod.DELETE, "/tasks/" + id, Map.of(), null, jobs -> {
			jobs.delete(id);
			return null;
		});
	}

	/**
	 * 启用普通任务调度。
	 * @param serviceId 目录中已启用任务调度的服务名
	 * @param id 任务 UUID
	 * @return 启用结果
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	@Operation(summary = "启用普通任务调度")
	@SysLog("启用普通任务调度")
	@PostMapping("/{serviceId}/tasks/{id}/enable")
	@HasPermission("job_sys_job_start_job")
	public R<?> enable(@PathVariable String serviceId, @PathVariable String id) {
		return invoke(serviceId, HttpMethod.POST, "/tasks/" + id + "/enable", Map.of(), null, jobs -> {
			jobs.enable(id);
			return null;
		});
	}

	/**
	 * 暂停普通任务调度。
	 * @param serviceId 目录中已启用任务调度的服务名
	 * @param id 任务 UUID
	 * @return 暂停结果
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	@Operation(summary = "暂停普通任务调度")
	@SysLog("暂停普通任务调度")
	@PostMapping("/{serviceId}/tasks/{id}/pause")
	@HasPermission("job_sys_job_shutdown_job")
	public R<?> pause(@PathVariable String serviceId, @PathVariable String id) {
		return invoke(serviceId, HttpMethod.POST, "/tasks/" + id + "/pause", Map.of(), null, jobs -> {
			jobs.pause(id);
			return null;
		});
	}

	/**
	 * 手动触发一次普通任务。
	 * @param serviceId 目录中已启用任务调度的服务名
	 * @param id 任务 UUID
	 * @return 触发结果
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行或已触发
	 */
	@Operation(summary = "手动触发一次普通任务")
	@SysLog("手动触发一次普通任务")
	@PostMapping("/{serviceId}/tasks/{id}/run")
	@HasPermission("job_sys_job_run_job")
	public R<?> run(@PathVariable String serviceId, @PathVariable String id) {
		return invoke(serviceId, HttpMethod.POST, "/tasks/" + id + "/run", Map.of(), null, jobs -> {
			jobs.run(id);
			return null;
		});
	}

	/**
	 * 分页查询本租户普通任务的执行日志。
	 * @param serviceId 目录中已启用任务调度的服务名
	 * @param jobId 任务 UUID，空串表示全部
	 * @param name 名称筛选，空串表示全部
	 * @param status 执行状态，空串表示全部
	 * @param current 页码，从 1 开始
	 * @param size 每页条数，取值 1 到 100
	 * @return 执行日志分页
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 分页条件无效
	 */
	@Operation(summary = "分页查询本租户的执行日志")
	@GetMapping("/{serviceId}/logs")
	@HasPermission("job_sys_job_view")
	public R<?> logs(@PathVariable String serviceId, @RequestParam(defaultValue = "") String jobId,
			@RequestParam(defaultValue = "") String name, @RequestParam(defaultValue = "") String status,
			@RequestParam(defaultValue = "1") int current, @RequestParam(defaultValue = "20") int size) {
		return invoke(serviceId, HttpMethod.GET, "/logs",
				Map.of("jobId", jobId, "name", name, "status", status, "current", current, "size", size), null,
				jobs -> jobs.logs(jobId, name, status, current, size));
	}

	/**
	 * 删除一条已结束的执行日志。
	 * @param serviceId 目录中已启用任务调度的服务名
	 * @param id 执行日志 UUID
	 * @return 删除结果
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 记录标识无效、记录不存在或任务尚未结束
	 */
	@Operation(summary = "删除一条已结束的执行日志")
	@SysLog("删除一条已结束的执行日志")
	@DeleteMapping("/{serviceId}/logs/{id}")
	@HasPermission("job_sys_job_del")
	public R<?> deleteLog(@PathVariable String serviceId, @PathVariable String id) {
		return invoke(serviceId, HttpMethod.DELETE, "/logs/" + id, Map.of(), null, jobs -> {
			jobs.deleteLog(id);
			return null;
		});
	}

	@ExceptionHandler(RestClientResponseException.class)
	public ResponseEntity<R<?>> workerError(RestClientResponseException ex) {
		String message = "任务执行器请求失败";
		try {
			R<?> error = ex.getResponseBodyAs(R.class);
			if (error != null && error.getMsg() != null) {
				message = error.getMsg();
			}
		}
		catch (RestClientException ignored) {
			// 下游可能返回网关生成的非 JSON 响应。
		}
		return ResponseEntity.status(ex.getStatusCode()).body(R.failed(message));
	}

	@ExceptionHandler(ResponseStatusException.class)
	public ResponseEntity<R<?>> directoryError(ResponseStatusException ex) {
		return ResponseEntity.status(ex.getStatusCode()).body(R.failed(ex.getReason()));
	}

	private R<?> invoke(String serviceId, HttpMethod method, String path, Map<String, Object> params, Object body,
			Function<JobManagementService, Object> local) {
		if (!path.matches("/(tasks|handlers|logs)(/[a-fA-F0-9-]{36})?(/(enable|pause|run))?")) {
			throw new IllegalArgumentException("无效的任务或记录标识");
		}
		if (directory.local(serviceId)) {
			return R.ok(local.apply(localJobs));
		}
		Long tenantId = JobManagementService.currentTenantId();
		ServiceInstance instance = directory.resolve(serviceId);
		String contextPath = instance.getMetadata().getOrDefault(JobProperties.PATH_METADATA, StrUtil.EMPTY);
		UriComponentsBuilder uri = UriComponentsBuilder.fromUri(instance.getUri())
			.path(contextPath)
			.path("/job-api")
			.path(path);
		params.forEach(uri::queryParam);
		String token = SecurityUtils.getToken();
		if (Objects.isNull(token)) {
			throw new AccessDeniedException("跨服务管理需要用户访问令牌");
		}
		RestClient.RequestBodySpec request = remote.method(method)
			.uri(uri.build().encode().toUri())
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.header(CommonConstants.TENANT_ID, tenantId.toString())
			// 标记为服务间调用，执行器据此跳过接口报文加解密（frame-common-encrypt-api）。
			.header(SecurityConstants.FEIGN_USER_AGENT, SecurityConstants.FROM_IN)
			.contentType(MediaType.APPLICATION_JSON);
		if (Objects.nonNull(body)) {
			request.body(body);
		}
		return request.retrieve().body(new ParameterizedTypeReference<R<Object>>() {
		});
	}

}
