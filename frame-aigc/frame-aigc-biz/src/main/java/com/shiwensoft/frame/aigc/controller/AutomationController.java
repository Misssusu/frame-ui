package com.shiwensoft.frame.aigc.controller;

import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;

import com.github.kagkarlsson.scheduler.exceptions.TaskInstanceCurrentlyExecutingException;
import com.shiwensoft.frame.aigc.dto.AiAutomationForm;
import com.shiwensoft.frame.aigc.service.AutomationService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/automation")
@RequiredArgsConstructor
public class AutomationController {

	private final AutomationService tasks;

	@GetMapping("/page")
	@HasPermission("knowledge_automation_view")
	public R<?> page(@RequestParam(required = false) String name, @RequestParam(defaultValue = "1") int current,
			@RequestParam(defaultValue = "20") int size) {
		return R.ok(tasks.page(false, name, null, null, current, size));
	}

	@GetMapping("/skills")
	@HasPermission({ "knowledge_automation_view", "knowledge_automation_add", "knowledge_automation_edit" })
	public R<?> skills() {
		return R.ok(tasks.skills());
	}

	@PostMapping
	@HasPermission("knowledge_automation_add")
	public R<?> create(@Valid @RequestBody AiAutomationForm form) {
		tasks.save(form, true);
		return R.ok();
	}

	@PutMapping
	@HasPermission("knowledge_automation_edit")
	public R<?> edit(@Valid @RequestBody AiAutomationForm form) {
		tasks.save(form, false);
		return R.ok();
	}

	/**
	 * 删除自动化任务，停止后续定时触发；已入队和执行中的记录继续执行，执行历史和产物文件保留。
	 * @param id 自动化任务 ID
	 * @return 删除结果
	 * @throws org.springframework.dao.EmptyResultDataAccessException 任务不存在、属于其他租户或不是自动化任务，返回 404
	 * @throws IllegalStateException 调度器正在触发该任务，返回 409
	 */
	@Operation(summary = "删除自动化任务")
	@SysLog("删除自动化任务")
	@DeleteMapping("/{id}")
	@HasPermission("knowledge_automation_del")
	public R<?> delete(@PathVariable String id) {
		tasks.delete(id);
		return R.ok();
	}

	@PostMapping("/{id}/enabled")
	@HasPermission("knowledge_automation_edit")
	public R<?> enable(@PathVariable String id, @RequestParam boolean enabled) {
		return R.ok(tasks.toggle(id, enabled));
	}

	@PostMapping("/{id}/run")
	@HasPermission("knowledge_automation_run")
	public R<?> run(@PathVariable String id) {
		tasks.manual(id);
		return R.ok();
	}

	@GetMapping("/history")
	@HasPermission("knowledge_automation_view")
	public R<?> history(@RequestParam(required = false) String name, @RequestParam(required = false) String taskId,
			@RequestParam(required = false) String status, @RequestParam(defaultValue = "1") int current,
			@RequestParam(defaultValue = "20") int size) {
		return R.ok(tasks.page(true, name, taskId, status, current, size));
	}

	@GetMapping("/history/{id}")
	@HasPermission("knowledge_automation_view")
	public R<?> detail(@PathVariable String id) {
		return R.ok(tasks.detail(id));
	}

	@PostMapping("/history/{id}/rerun")
	@HasPermission("knowledge_automation_run")
	public R<?> rerun(@PathVariable String id) {
		tasks.rerun(id);
		return R.ok();
	}

	/**
	 * 取消等待中或执行中的自动化记录。
	 * @param id 执行记录 ID
	 * @return 取消结果
	 * @throws IllegalStateException 记录不存在、属于其他租户或已结束
	 */
	@Operation(summary = "取消自动化执行")
	@SysLog("取消自动化执行")
	@PostMapping("/history/{id}/cancel")
	@HasPermission("knowledge_automation_run")
	public R<?> cancel(@PathVariable String id) {
		tasks.cancel(id);
		return R.ok();
	}

	@GetMapping("/history/{run}/files/{file}")
	@HasPermission("knowledge_automation_view")
	public ResponseEntity<byte[]> file(@PathVariable String run, @PathVariable String file) {
		var artifact = tasks.download(run, file);
		return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename(artifact.name(), StandardCharsets.UTF_8).build().toString())
			.body(artifact.content());
	}

	@ExceptionHandler(EmptyResultDataAccessException.class)
	public ResponseEntity<R<?>> missing() {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(R.failed("任务、执行记录或文件不可用"));
	}

	@ExceptionHandler({ IllegalArgumentException.class, DateTimeException.class })
	public ResponseEntity<R<?>> invalid(RuntimeException error) {
		return ResponseEntity.badRequest().body(R.failed(error.getMessage()));
	}

	@ExceptionHandler({ IllegalStateException.class, TaskInstanceCurrentlyExecutingException.class })
	public ResponseEntity<R<?>> conflict(RuntimeException error) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(R.failed(error.getMessage()));
	}

}
