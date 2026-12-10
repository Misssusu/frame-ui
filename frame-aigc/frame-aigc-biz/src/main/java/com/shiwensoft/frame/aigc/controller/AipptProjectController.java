package com.shiwensoft.frame.aigc.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.dto.AipptDraftSaveDTO;
import com.shiwensoft.frame.aigc.dto.AipptOutlineTextApplyDTO;
import com.shiwensoft.frame.aigc.dto.AipptVisualReviewDTO;
import com.shiwensoft.frame.aigc.entity.AipptProjectEntity;
import com.shiwensoft.frame.aigc.enums.AipptProjectStatusEnum;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.support.exception.AipptDataException;
import com.shiwensoft.frame.aigc.support.exception.AipptNotFoundException;
import com.shiwensoft.frame.aigc.support.exception.AipptStateConflictException;
import com.shiwensoft.frame.aigc.service.AipptProjectService;
import com.shiwensoft.frame.aigc.service.AipptDocumentService;
import com.shiwensoft.frame.aigc.support.aippt.AipptDocumentContent;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.common.security.component.PermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

/**
 * AI 演示文稿项目接口。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aippt/project")
@Tag(description = "aipptProject", name = "AI 演示文稿项目")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AipptProjectController {

	private final AipptProjectService projectService;
	private final AipptDocumentService documentService;
	private final PermissionService permissionService;

	@GetMapping("/page")
	@HasPermission("knowledge_aippt_view")
	@Operation(summary = "查询我的演示文稿项目")
	public R<?> page(@ParameterObject Page<AipptProjectEntity> page,
			@RequestParam(required = false) String title,
			@RequestParam(required = false) AipptProjectStatusEnum status) {
		return R.ok(projectService.page(page, title, status));
	}

	@GetMapping("/{id}")
	@HasPermission("knowledge_aippt_view")
	@Operation(summary = "查询演示文稿项目详情")
	public R<?> get(@PathVariable Long id) {
		return R.ok(projectService.get(id));
	}

	@PostMapping("/draft")
	@HasPermission("knowledge_aippt_add")
	@Operation(summary = "新建并保存内容规划草稿")
	public R<?> createDraft(@Valid @RequestBody AipptDraftSaveDTO dto) {
		return R.ok(projectService.savePlanningDraft(null, dto));
	}

	@PostMapping("/{id}/draft")
	@HasPermission("knowledge_aippt_edit")
	@Operation(summary = "更新内容规划草稿")
	public R<?> updateDraft(@PathVariable Long id, @Valid @RequestBody AipptDraftSaveDTO dto) {
		return R.ok(projectService.savePlanningDraft(id, dto));
	}

	@PostMapping("/outline/apply")
	@HasPermission("knowledge_aippt_add")
	@Operation(summary = "确认大纲文本并创建内容规划草稿")
	public R<?> createFromOutlineText(@Valid @RequestBody AipptOutlineTextApplyDTO dto) {
		return R.ok(projectService.applyOutlineText(null, dto));
	}

	@PostMapping("/{id}/outline/apply")
	@HasPermission("knowledge_aippt_edit")
	@Operation(summary = "确认大纲文本并更新内容规划草稿")
	public R<?> updateFromOutlineText(@PathVariable Long id,
			@Valid @RequestBody AipptOutlineTextApplyDTO dto) {
		return R.ok(projectService.applyOutlineText(id, dto));
	}

	@PostMapping("/{id}/visual-review")
	@HasPermission("knowledge_aippt_edit")
	@Operation(summary = "保存单页可视化审阅结果")
	public R<?> reviewVisual(@PathVariable Long id, @Valid @RequestBody AipptVisualReviewDTO dto) {
		return R.ok(projectService.reviewVisual(id, dto));
	}

	@PostMapping(value = "/{id}/document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@HasPermission("knowledge_aippt_edit")
	@Operation(summary = "注册浏览器生成的初始 PPTX")
	public R<?> registerDocument(@PathVariable Long id, @RequestParam Integer projectVersion,
			@RequestPart("file") MultipartFile file) {
		return R.ok(documentService.register(id, projectVersion, file));
	}

	@PostMapping("/{id}/cover")
	@HasPermission("knowledge_aippt_edit")
	@Operation(summary = "使用 PPTX 首页重新生成项目封面")
	public R<?> refreshCover(@PathVariable Long id) {
		return R.ok(documentService.refreshCover(id));
	}

	@GetMapping("/{id}/document")
	@HasPermission("knowledge_aippt_view")
	@Operation(summary = "下载项目 PPTX")
	public ResponseEntity<byte[]> downloadDocument(@PathVariable Long id) {
		return documentResponse(documentService.download(id));
	}

	@GetMapping("/{id}/editor-config")
	@HasPermission("knowledge_aippt_view")
	@Operation(summary = "获取 ONLYOFFICE 编辑器配置")
	public R<?> editorConfig(@PathVariable Long id) {
		return R.ok(documentService.editorConfig(id, permissionService.hasPermission("knowledge_aippt_edit")));
	}

	@PostMapping("/{id}/copy")
	@HasPermission("knowledge_aippt_add")
	@Operation(summary = "复制演示文稿草稿")
	public R<?> copy(@PathVariable Long id) {
		return R.ok(projectService.copy(id));
	}

	@DeleteMapping("/{id}")
	@HasPermission("knowledge_aippt_del")
	@Operation(summary = "删除演示文稿项目")
	public R<?> remove(@PathVariable Long id) {
		projectService.remove(id);
		return R.ok();
	}

	@ExceptionHandler(AipptStateConflictException.class)
	public ResponseEntity<R<?>> handleStateConflict(AipptStateConflictException exception) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(R.failed(exception.getMessage()));
	}

	@ExceptionHandler(AipptBadRequestException.class)
	public ResponseEntity<R<?>> handleBadRequest(AipptBadRequestException exception) {
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(R.failed(exception.getMessage()));
	}

	@ExceptionHandler(AipptNotFoundException.class)
	public ResponseEntity<R<?>> handleNotFound(AipptNotFoundException exception) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(R.failed(exception.getMessage()));
	}

	@ExceptionHandler(AipptDataException.class)
	public ResponseEntity<R<?>> handleDataError(AipptDataException exception) {
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(R.failed(exception.getMessage()));
	}

	private ResponseEntity<byte[]> documentResponse(AipptDocumentContent content) {
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(content.contentType()))
			.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
				.filename(content.filename(), StandardCharsets.UTF_8).build().toString())
			.body(content.bytes());
	}

}
