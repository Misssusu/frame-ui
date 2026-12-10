package com.shiwensoft.frame.common.job.web;

import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.job.annotation.EnableFrameDbJob;
import com.shiwensoft.frame.common.job.model.JobRequest;
import com.shiwensoft.frame.common.job.service.JobManagementService;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

/** 向任务管理入口提供本执行器的任务操作，使用来访用户的权限和租户身份。 */
@RestController
@ConditionalOnBean(annotation = EnableFrameDbJob.class)
@Tag(name = "本地任务执行器")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
@RequiredArgsConstructor
public class JobController {

	private final JobManagementService jobs;

	/**
	 * 查询可用于普通任务的处理器。
	 * @return 处理器列表
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 */
	@Operation(summary = "查询可用于普通任务的处理器")
	@GetMapping("/job-api/handlers")
	@HasPermission("job_sys_job_view")
	public R<?> handlers() {
		return R.ok(jobs.handlers());
	}

	/**
	 * 分页查询本租户的任务。
	 * @param name 名称筛选，空串表示全部
	 * @param enabled 启用状态，null 表示全部
	 * @param current 页码，从 1 开始
	 * @param size 每页条数，取值 1 到 100
	 * @return 任务分页
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 分页条件无效
	 */
	@Operation(summary = "分页查询本租户的任务")
	@GetMapping("/job-api/tasks")
	@HasPermission("job_sys_job_view")
	public R<?> tasks(@RequestParam(defaultValue = "") String name, @RequestParam(required = false) Boolean enabled,
			@RequestParam(defaultValue = "1") int current, @RequestParam(defaultValue = "20") int size) {
		return R.ok(jobs.tasks(name, enabled, current, size));
	}

	/**
	 * 创建暂停状态的普通任务。
	 * @param request 通过校验的任务定义
	 * @return 新任务
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 */
	@Operation(summary = "创建暂停状态的普通任务")
	@PostMapping("/job-api/tasks")
	@HasPermission("job_sys_job_add")
	public R<?> create(@Valid @RequestBody JobRequest request) {
		return R.ok(jobs.create(request));
	}

	/**
	 * 修改普通任务的计划和参数。
	 * @param id 任务 UUID
	 * @param request 通过校验的任务定义
	 * @return 更新后的任务
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	@Operation(summary = "修改普通任务的计划和参数")
	@PutMapping("/job-api/tasks/{id}")
	@HasPermission("job_sys_job_edit")
	public R<?> update(@PathVariable String id, @Valid @RequestBody JobRequest request) {
		return R.ok(jobs.update(id, request));
	}

	/**
	 * 删除普通任务。
	 * @param id 任务 UUID
	 * @return 删除结果
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	@Operation(summary = "删除普通任务")
	@DeleteMapping("/job-api/tasks/{id}")
	@HasPermission("job_sys_job_del")
	public R<?> delete(@PathVariable String id) {
		jobs.delete(id);
		return R.ok();
	}

	/**
	 * 启用普通任务调度。
	 * @param id 任务 UUID
	 * @return 启用结果
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	@Operation(summary = "启用普通任务调度")
	@PostMapping("/job-api/tasks/{id}/enable")
	@HasPermission("job_sys_job_start_job")
	public R<?> enable(@PathVariable String id) {
		jobs.enable(id);
		return R.ok();
	}

	/**
	 * 暂停普通任务调度。
	 * @param id 任务 UUID
	 * @return 暂停结果
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	@Operation(summary = "暂停普通任务调度")
	@PostMapping("/job-api/tasks/{id}/pause")
	@HasPermission("job_sys_job_shutdown_job")
	public R<?> pause(@PathVariable String id) {
		jobs.pause(id);
		return R.ok();
	}

	/**
	 * 手动触发一次普通任务。
	 * @param id 任务 UUID
	 * @return 触发结果
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 * @throws IllegalStateException 任务正在执行
	 */
	@Operation(summary = "手动触发一次普通任务")
	@PostMapping("/job-api/tasks/{id}/run")
	@HasPermission("job_sys_job_run_job")
	public R<?> run(@PathVariable String id) {
		jobs.run(id);
		return R.ok();
	}

	/**
	 * 分页查询本租户的执行日志。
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
	@GetMapping("/job-api/logs")
	@HasPermission("job_sys_job_view")
	public R<?> logs(@RequestParam(defaultValue = "") String jobId, @RequestParam(defaultValue = "") String name,
			@RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "1") int current,
			@RequestParam(defaultValue = "20") int size) {
		return R.ok(jobs.logs(jobId, name, status, current, size));
	}

	/**
	 * 删除一条已结束的执行日志。
	 * @param id 执行日志 UUID
	 * @return 删除结果
	 * @throws AccessDeniedException 用户未登录、缺少租户身份或无权操作
	 * @throws IllegalArgumentException 任务定义、记录标识或操作对象无效
	 */
	@Operation(summary = "删除一条已结束的执行日志")
	@DeleteMapping("/job-api/logs/{id}")
	@HasPermission("job_sys_job_del")
	public R<?> deleteLog(@PathVariable String id) {
		jobs.deleteLog(id);
		return R.ok();
	}

}
