package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.service.AipptTemplateService;
import com.shiwensoft.frame.aigc.support.exception.AipptDataException;
import com.shiwensoft.frame.aigc.support.exception.AipptNotFoundException;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 演示文稿内置模板只读接口。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aippt/template")
@Tag(description = "aipptTemplate", name = "AI 演示文稿内置模板")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AipptTemplateController {

	private final AipptTemplateService templateService;

	@GetMapping("/list")
	@HasPermission("knowledge_aippt_view")
	@Operation(summary = "查询已启用的演示文稿模板")
	public R<?> list() {
		return R.ok(templateService.listEnabled());
	}

	@GetMapping("/{id}")
	@HasPermission("knowledge_aippt_view")
	@Operation(summary = "查询已启用的演示文稿模板详情")
	public R<?> get(@PathVariable Long id) {
		return R.ok(templateService.getEnabled(id));
	}

	@ExceptionHandler(AipptNotFoundException.class)
	public ResponseEntity<R<?>> handleNotFound(AipptNotFoundException exception) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(R.failed(exception.getMessage()));
	}

	@ExceptionHandler(AipptDataException.class)
	public ResponseEntity<R<?>> handleDataError(AipptDataException exception) {
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(R.failed(exception.getMessage()));
	}

}
