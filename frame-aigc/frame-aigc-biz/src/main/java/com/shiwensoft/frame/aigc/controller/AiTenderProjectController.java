package com.shiwensoft.frame.aigc.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.dto.AiTenderOutlineSaveDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderReferenceDatasetsDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderRequirementsSaveDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderRunStartDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderSectionSaveDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderSettingsDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderVisualStatusDTO;
import com.shiwensoft.frame.aigc.entity.AiTenderProjectEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderProjectStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderProjectTypeEnum;
import com.shiwensoft.frame.aigc.service.AiTenderWorkflowService;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderDocumentContent;
import com.shiwensoft.frame.aigc.support.exception.AiTenderBadRequestException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderDataException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderNotFoundException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderStateConflictException;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * AI 投标项目接口。
 * <p>
 * 所有端点均受知识库菜单权限控制；模型任务异步执行，调用方通过运行状态接口轮询结果。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiTender/project")
@Tag(description = "aiTenderProject", name = "AI 投标项目")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiTenderProjectController {

	private static final MediaType DOCX_MEDIA_TYPE = MediaType
		.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");

	private final AiTenderWorkflowService workflowService;

	/**
	 * 分页查询 AI 投标项目。
	 * @param page 分页参数
	 * @param projectName 项目名称
	 * @param projectType 项目类型
	 * @param status 项目状态
	 * @return 项目分页
	 */
	@GetMapping("/page")
	@HasPermission("knowledge_aiTender_view")
	@Operation(summary = "分页查询 AI 投标项目")
	public R<?> page(@ParameterObject Page<AiTenderProjectEntity> page,
			@RequestParam(required = false) String projectName,
			@RequestParam(required = false) AiTenderProjectTypeEnum projectType,
			@RequestParam(required = false) AiTenderProjectStatusEnum status) {
		return R.ok(workflowService.page(page, projectName, projectType, status));
	}

	/**
	 * 查询 AI 投标工作区。
	 * @param id 项目 ID
	 * @return 工作区数据
	 */
	@GetMapping("/{id}")
	@HasPermission("knowledge_aiTender_view")
	@Operation(summary = "查询 AI 投标工作区")
	public R<?> get(@PathVariable Long id) {
		return R.ok(workflowService.getWorkspace(id));
	}

	/**
	 * 按需查询招标源文件解析正文。
	 * @param id 项目 ID
	 * @return 包含解析正文的源文件
	 */
	@GetMapping("/{id}/source")
	@HasPermission("knowledge_aiTender_view")
	@Operation(summary = "查询招标源文件解析正文")
	public R<?> getSource(@PathVariable Long id) {
		return R.ok(workflowService.getSource(id));
	}

	/**
	 * 按需查询单个章节正文。
	 * @param id 项目 ID
	 * @param sectionId 章节 ID
	 * @return 包含正文的章节
	 */
	@GetMapping("/{id}/sections/{sectionId}")
	@HasPermission("knowledge_aiTender_view")
	@Operation(summary = "查询 AI 投标章节正文")
	public R<?> getSection(@PathVariable Long id, @PathVariable Long sectionId) {
		return R.ok(workflowService.getSection(id, sectionId));
	}

	/**
	 * 上传招标文件并创建项目。
	 * @param file 招标文件
	 * @param projectName 项目名称
	 * @param projectType 项目类型
	 * @param modelName 模型名称
	 * @param autoIllustration 是否自动生成信息图
	 * @param datasetIds 知识库 ID 列表
	 * @param referenceFiles 项目引用文件
	 * @return 新建项目工作区
	 */
	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@HasPermission("knowledge_aiTender_add")
	@SysLog("创建 AI 投标项目")
	@Operation(summary = "上传招标文件并创建项目")
	public R<?> create(@RequestPart("file") MultipartFile file,
			@RequestParam(required = false) String projectName,
			@RequestParam(required = false) AiTenderProjectTypeEnum projectType,
			@RequestParam(required = false) String modelName,
			@RequestParam(required = false, defaultValue = "false") Boolean autoIllustration,
			@RequestParam(required = false) List<Long> datasetIds,
			@RequestPart(required = false) List<MultipartFile> referenceFiles) {
		return R.ok(workflowService.create(file, projectName, projectType, modelName, autoIllustration, datasetIds,
				referenceFiles));
	}

	/**
	 * 覆盖项目选择的知识库引用。
	 * @param id 项目 ID
	 * @param dto 知识库选择
	 * @return 更新后的工作区
	 */
	@PostMapping("/{id}/references/datasets")
	@HasPermission("knowledge_aiTender_edit")
	@SysLog("保存 AI 投标知识库引用")
	@Operation(summary = "保存 AI 投标知识库引用")
	public R<?> saveReferenceDatasets(@PathVariable Long id,
			@Valid @RequestBody AiTenderReferenceDatasetsDTO dto) {
		return R.ok(workflowService.saveReferenceDatasets(id, dto));
	}

	/**
	 * 上传项目专属引用资料。
	 * @param id 项目 ID
	 * @param files 引用文件
	 * @return 更新后的工作区
	 */
	@PostMapping(value = "/{id}/references/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@HasPermission("knowledge_aiTender_edit")
	@SysLog("上传 AI 投标引用资料")
	@Operation(summary = "上传 AI 投标引用资料")
	public R<?> uploadReferenceFiles(@PathVariable Long id,
			@RequestPart("files") List<MultipartFile> files) {
		return R.ok(workflowService.uploadReferenceFiles(id, files));
	}

	/**
	 * 删除项目引用资料元数据。
	 * @param id 项目 ID
	 * @param referenceId 引用资料 ID
	 * @return 操作结果
	 */
	@DeleteMapping("/{id}/references/{referenceId}")
	@HasPermission("knowledge_aiTender_edit")
	@SysLog("删除 AI 投标引用资料")
	@Operation(summary = "删除 AI 投标引用资料")
	public R<?> removeReference(@PathVariable Long id, @PathVariable Long referenceId) {
		workflowService.removeReference(id, referenceId);
		return R.ok();
	}

	/**
	 * 保存项目生成设置。
	 * @param id 项目 ID
	 * @param dto 生成设置
	 * @return 更新后的工作区
	 */
	@PostMapping("/{id}/settings")
	@HasPermission("knowledge_aiTender_edit")
	@SysLog("保存 AI 投标生成设置")
	@Operation(summary = "保存 AI 投标生成设置")
	public R<?> saveSettings(@PathVariable Long id, @Valid @RequestBody AiTenderSettingsDTO dto) {
		return R.ok(workflowService.saveSettings(id, dto));
	}

	/**
	 * 保存浏览器渲染的信息图 PNG。
	 * @param id 项目 ID
	 * @param visualId 信息图 ID
	 * @param file PNG 文件
	 * @return 更新后的工作区
	 */
	@PostMapping(value = "/{id}/visuals/{visualId}/render", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@HasPermission("knowledge_aiTender_edit")
	@SysLog("保存 AI 投标信息图 PNG")
	@Operation(summary = "保存 AI 投标信息图 PNG")
	public R<?> saveRenderedVisual(@PathVariable Long id, @PathVariable Long visualId,
			@RequestPart("file") MultipartFile file) {
		return R.ok(workflowService.saveRenderedVisual(id, visualId, file));
	}

	/**
	 * 静默标记信息图渲染失败。
	 * @param id 项目 ID
	 * @param visualId 信息图 ID
	 * @return 操作结果
	 */
	@PostMapping("/{id}/visuals/{visualId}/render-failed")
	@HasPermission("knowledge_aiTender_edit")
	@Operation(summary = "标记 AI 投标信息图渲染失败")
	public R<?> failRenderedVisual(@PathVariable Long id, @PathVariable Long visualId) {
		workflowService.failRenderedVisual(id, visualId);
		return R.ok();
	}

	/**
	 * 启用或停用信息图。
	 * @param id 项目 ID
	 * @param visualId 信息图 ID
	 * @param dto 启用状态
	 * @return 更新后的工作区
	 */
	@PostMapping("/{id}/visuals/{visualId}/status")
	@HasPermission("knowledge_aiTender_edit")
	@SysLog("切换 AI 投标信息图状态")
	@Operation(summary = "启用或停用 AI 投标信息图")
	public R<?> setVisualEnabled(@PathVariable Long id, @PathVariable Long visualId,
			@Valid @RequestBody AiTenderVisualStatusDTO dto) {
		return R.ok(workflowService.setVisualEnabled(id, visualId, dto));
	}

	/**
	 * 删除信息图。
	 * @param id 项目 ID
	 * @param visualId 信息图 ID
	 * @return 操作结果
	 */
	@DeleteMapping("/{id}/visuals/{visualId}")
	@HasPermission("knowledge_aiTender_edit")
	@SysLog("删除 AI 投标信息图")
	@Operation(summary = "删除 AI 投标信息图")
	public R<?> removeVisual(@PathVariable Long id, @PathVariable Long visualId) {
		workflowService.removeVisual(id, visualId);
		return R.ok();
	}

	/**
	 * 删除 AI 投标项目。
	 * @param id 项目 ID
	 * @return 操作结果
	 */
	@DeleteMapping("/{id}")
	@HasPermission("knowledge_aiTender_del")
	@SysLog("删除 AI 投标项目")
	@Operation(summary = "删除 AI 投标项目")
	public R<?> remove(@PathVariable Long id) {
		workflowService.remove(id);
		return R.ok();
	}

	/**
	 * 保存招标要求与评分条目。
	 * @param id 项目 ID
	 * @param dto 招标要求
	 * @return 更新后的工作区
	 */
	@PostMapping("/{id}/requirements")
	@HasPermission("knowledge_aiTender_edit")
	@SysLog("保存 AI 投标响应矩阵")
	@Operation(summary = "保存招标要求与评分条目")
	public R<?> updateRequirements(@PathVariable Long id, @Valid @RequestBody AiTenderRequirementsSaveDTO dto) {
		return R.ok(workflowService.updateRequirements(id, dto));
	}

	/**
	 * 保存投标文件大纲。
	 * @param id 项目 ID
	 * @param dto 大纲数据
	 * @return 更新后的工作区
	 */
	@PostMapping("/{id}/outline")
	@HasPermission("knowledge_aiTender_edit")
	@SysLog("保存 AI 投标大纲")
	@Operation(summary = "保存投标文件大纲")
	public R<?> saveOutline(@PathVariable Long id, @Valid @RequestBody AiTenderOutlineSaveDTO dto) {
		return R.ok(workflowService.saveOutline(id, dto));
	}

	/**
	 * 保存投标文件章节正文。
	 * @param id 项目 ID
	 * @param sectionId 章节 ID
	 * @param dto 章节正文
	 * @return 更新后的工作区
	 */
	@PostMapping("/{id}/sections/{sectionId}")
	@HasPermission("knowledge_aiTender_edit")
	@SysLog("保存 AI 投标章节正文")
	@Operation(summary = "保存投标文件章节正文")
	public R<?> saveSection(@PathVariable Long id, @PathVariable Long sectionId,
			@Valid @RequestBody AiTenderSectionSaveDTO dto) {
		return R.ok(workflowService.saveSection(id, sectionId, dto));
	}

	/**
	 * 启动 AI 投标工作流任务。
	 * @param id 项目 ID
	 * @param dto 运行参数
	 * @return 运行状态
	 */
	@PostMapping("/{id}/runs")
	@HasPermission("knowledge_aiTender_edit")
	@SysLog("启动 AI 投标任务")
	@Operation(summary = "启动 AI 投标工作流任务")
	public R<?> startRun(@PathVariable Long id, @Valid @RequestBody AiTenderRunStartDTO dto) {
		return R.ok(workflowService.startRun(id, dto));
	}

	/**
	 * 查询 AI 投标任务状态。
	 * @param runId 运行 ID
	 * @return 运行状态
	 */
	@GetMapping("/runs/{runId}")
	@HasPermission("knowledge_aiTender_view")
	@Operation(summary = "查询 AI 投标任务状态")
	public R<?> getRun(@PathVariable Long runId) {
		return R.ok(workflowService.getRun(runId));
	}

	/**
	 * 导出投标文件 DOCX。
	 * @param id 项目 ID
	 * @return DOCX 文件
	 */
	@GetMapping("/{id}/export")
	@HasPermission("knowledge_aiTender_view")
	@Operation(summary = "导出投标文件 DOCX")
	public ResponseEntity<byte[]> export(@PathVariable Long id) {
		AiTenderDocumentContent document = workflowService.exportDocx(id);
		return ResponseEntity.ok()
			.contentType(DOCX_MEDIA_TYPE)
			.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
				.filename(document.filename(), StandardCharsets.UTF_8)
				.build()
				.toString())
			.body(document.bytes());
	}

	/**
	 * 将工作流状态冲突映射为 HTTP 409。
	 * @param exception 状态冲突
	 * @return 错误响应
	 */
	@ExceptionHandler(AiTenderStateConflictException.class)
	public ResponseEntity<R<?>> handleStateConflict(AiTenderStateConflictException exception) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(R.failed(exception.getMessage()));
	}

	/**
	 * 将请求参数异常映射为 HTTP 400。
	 * @param exception 参数异常
	 * @return 错误响应
	 */
	@ExceptionHandler(AiTenderBadRequestException.class)
	public ResponseEntity<R<?>> handleBadRequest(AiTenderBadRequestException exception) {
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(R.failed(exception.getMessage()));
	}

	/**
	 * 将资源不存在异常映射为 HTTP 404。
	 * @param exception 资源不存在异常
	 * @return 错误响应
	 */
	@ExceptionHandler(AiTenderNotFoundException.class)
	public ResponseEntity<R<?>> handleNotFound(AiTenderNotFoundException exception) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(R.failed(exception.getMessage()));
	}

	/**
	 * 将持久化或外部依赖异常映射为 HTTP 500。
	 * @param exception 数据异常
	 * @return 错误响应
	 */
	@ExceptionHandler(AiTenderDataException.class)
	public ResponseEntity<R<?>> handleDataError(AiTenderDataException exception) {
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(R.failed(exception.getMessage()));
	}

}
