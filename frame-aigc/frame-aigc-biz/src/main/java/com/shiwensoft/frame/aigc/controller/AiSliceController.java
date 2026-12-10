package com.shiwensoft.frame.aigc.controller;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.constant.SourceTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiDocumentDTO;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallRequestDTO;
import com.shiwensoft.frame.aigc.dto.ManualQaDTO;
import com.shiwensoft.frame.aigc.dto.ManualQaUpdateDTO;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.service.AiDocumentService;
import com.shiwensoft.frame.aigc.service.AiSliceService;
import com.shiwensoft.frame.aigc.support.liteflow.document.DocumentProcessService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.excel.annotation.ResponseExcel;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;

/**
 * 知识切片控制器 管理知识库文档的切片数据，支持切片的增删改查和向量召回测试
 *
 * @author pig
 * @date 2024-03-14 13:39:40
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiSlice")
@Tag(description = "aiSlice", name = "知识切片管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiSliceController {

	private final AiSliceService aiSliceService;

	private final AiDocumentService documentService;

	private final DocumentProcessService documentProcessService;

	/**
	 * 分页查询知识切片列表 支持按文档ID、名称、状态、内容等条件查询，按命中次数倒序排列
	 * @param page 分页对象
	 * @param aiSlice 查询条件
	 * @param datasetId 数据集ID，用于筛选特定数据集下的切片
	 * @return 分页的切片列表
	 */
	@Operation(summary = "分页查询", description = "分页查询")
	@GetMapping("/page")
	@HasPermission("knowledge_aiSlice_view")
	public R getAiSlicePage(@ParameterObject Page page, @ParameterObject AiSliceEntity aiSlice,
			@ParameterObject Long datasetId) {
		LambdaQueryWrapper<AiSliceEntity> wrapper = Wrappers.lambdaQuery();
		wrapper.eq(Objects.nonNull(aiSlice.getDocumentId()), AiSliceEntity::getDocumentId, aiSlice.getDocumentId());
		wrapper.like(StrUtil.isNotBlank(aiSlice.getName()), AiSliceEntity::getName, aiSlice.getName());
		wrapper.like(StrUtil.isNotBlank(aiSlice.getSliceStatus()), AiSliceEntity::getSliceStatus,
				aiSlice.getSliceStatus());
		wrapper.like(StrUtil.isNotBlank(aiSlice.getContent()), AiSliceEntity::getContent, aiSlice.getContent());
		// 命中次数相同时按唯一 ID 排序，避免分页查询出现重复或遗漏。
		wrapper.orderByAsc(AiSliceEntity::getSliceId);

		if (Objects.nonNull(datasetId)) {
			List<Long> list = documentService
				.list(Wrappers.<AiDocumentEntity>lambdaQuery().eq(AiDocumentEntity::getDatasetId, datasetId))
				.stream()
				.map(AiDocumentEntity::getId)
				.toList();
			wrapper.in(CollUtil.isNotEmpty(list), AiSliceEntity::getDocumentId, list);
		}

		return R.ok(aiSliceService.page(page, wrapper));
	}

	/**
	 * 通过ID查询知识切片详情 获取单个切片的完整信息
	 * @param id 切片ID
	 * @return 切片详情
	 */
	@Operation(summary = "通过id查询", description = "通过id查询")
	@GetMapping("/{id}")
	@HasPermission("knowledge_aiSlice_view")
	public R getById(@PathVariable("id") Long id) {
		return R.ok(aiSliceService.getById(id));
	}

	/**
	 * 执行向量召回测试 根据用户输入的文本在向量数据库中查找相似的知识切片
	 * @param requestDTO 召回请求参数，包含查询文本和召回数量等
	 * @return 召回的相似切片列表
	 */
	@Operation(summary = "召回测试", description = "通过用户输入的文本执行召回测试")
	@GetMapping("/recall")
	@HasPermission("knowledge_aiSlice_view")
	public R recall(AiSliceReCallRequestDTO requestDTO) {
		return R.ok(aiSliceService.recall(requestDTO));
	}

	/**
	 * 新增知识切片 手动添加知识切片到文档中
	 * @param aiSlice 切片实体
	 * @return 操作结果
	 */
	@Operation(summary = "新增知识切片", description = "新增知识切片")
	@SysLog("新增知识切片")
	@PostMapping
	@HasPermission("knowledge_aiSlice_add")
	public R save(@RequestBody AiSliceEntity aiSlice) {
		return R.ok(aiSliceService.save(aiSlice));
	}

	/**
	 * 修改知识切片 更新切片内容并重新生成向量
	 * <p>
	 * 使用 LiteFlow 流程处理：加载上下文 → 更新切片数据 → 向量化 → 标记完成
	 * @param aiSlice 切片实体
	 * @return 操作结果
	 */
	@Operation(summary = "修改知识切片", description = "修改知识切片")
	@SysLog("修改知识切片")
	@PutMapping
	@HasPermission("knowledge_aiSlice_edit")
	public R updateById(@RequestBody AiSliceEntity aiSlice) {
		Long tenantId = TenantContextHolder.getTenantId();
		documentProcessService.processSliceUpdate(aiSlice, tenantId);
		return R.ok();
	}

	/**
	 * 批量删除知识切片 删除切片数据并同步删除向量数据库中的嵌入向量
	 * @param ids 切片ID数组
	 * @return 操作结果
	 */
	@Operation(summary = "通过id删除知识切片", description = "通过id删除知识切片")
	@SysLog("通过id删除知识切片")
	@DeleteMapping
	@HasPermission("knowledge_aiSlice_del")
	public R removeById(@RequestBody Long[] ids) {
		return R.ok(aiSliceService.removeSliceAndEmbeddingById(CollUtil.toList(ids)));
	}

	/**
	 * 导出知识切片到Excel 将选中的知识切片导出为Excel文件
	 * @param aiSlice 查询条件
	 * @param ids 指定要导出的切片ID数组
	 * @return Excel文件流
	 */
	@ResponseExcel
	@GetMapping("/export")
	@HasPermission("knowledge_aiSlice_export")
	public List<AiSliceEntity> export(AiSliceEntity aiSlice, Long[] ids) {
		return aiSliceService
			.list(Wrappers.lambdaQuery(aiSlice).in(ArrayUtil.isNotEmpty(ids), AiSliceEntity::getSliceId, ids));
	}

	/**
	 * 手动录入问答对（客服模式专用）
	 * <p>
	 * 支持主问题、相似问法、答案附图等特性
	 * 使用 LiteFlow 流程处理：校验 → 接收 → 创建QA切片 → 向量化
	 * @param dto 手动问答数据
	 * @return 操作结果
	 */
	@Operation(summary = "手动录入问答", description = "手动录入问答对（客服模式专用）")
	@SysLog("手动录入问答")
	@PostMapping("/manual-qa")
	@HasPermission("knowledge_aiSlice_add")
	public R saveManualQa(@RequestBody @Valid ManualQaDTO dto) {
		Long tenantId = TenantContextHolder.getTenantId();
		AiDocumentDTO documentDTO = new AiDocumentDTO();
		documentDTO.setDatasetId(dto.getDatasetId());
		documentDTO.setSourceType(SourceTypeEnums.MANUAL_QA.getType());
		documentDTO.setManualQa(dto);
		documentProcessService.processManualQa(documentDTO, tenantId);
		return R.ok();
	}

	/**
	 * AI生成相似问法
	 * <p>
	 * 根据原问题和答案，使用AI生成相似的问法
	 * @param datasetId 知识库ID
	 * @param question 原问题
	 * @param answer 原答案
	 * @param count 生成数量（默认5）
	 * @return 生成的相似问法列表
	 */
	@Operation(summary = "AI生成相似问法", description = "根据原问题AI生成相似问法")
	@GetMapping("/generate-similar")
	@HasPermission("knowledge_aiSlice_add")
	public R generateSimilarQuestions(
			@RequestParam Long datasetId,
			@RequestParam String question,
			@RequestParam(required = false) String answer,
			@RequestParam(defaultValue = "5") Integer count) {
		return R.ok(aiSliceService.generateSimilarQuestions(datasetId, question, answer, count));
	}

	/**
	 * 获取手动问答详情
	 * <p>
	 * 根据文档ID查询问答详情，用于编辑回显
	 * @param documentId 文档ID
	 * @return 问答详情
	 */
	@Operation(summary = "获取手动问答详情", description = "根据文档ID获取问答详情用于编辑")
	@GetMapping("/manual-qa/{documentId}")
	@HasPermission("knowledge_aiSlice_view")
	public R getManualQaDetail(@PathVariable("documentId") Long documentId) {
		return R.ok(aiSliceService.getManualQaDetail(documentId));
	}

	/**
	 * 更新手动问答
	 * <p>
	 * 使用 LiteFlow 流程处理：加载文档 → 校验 → 清除旧数据 → 创建QA切片 → 向量化
	 * @param dto 更新参数
	 * @return 操作结果
	 */
	@Operation(summary = "更新手动问答", description = "更新手动问答（删除原向量，重新向量化）")
	@SysLog("更新手动问答")
	@PutMapping("/manual-qa")
	@HasPermission("knowledge_aiSlice_edit")
	public R updateManualQa(@RequestBody @Valid ManualQaUpdateDTO dto) {
		Long tenantId = TenantContextHolder.getTenantId();
		documentProcessService.updateManualQa(dto, tenantId);
		return R.ok();
	}

}
