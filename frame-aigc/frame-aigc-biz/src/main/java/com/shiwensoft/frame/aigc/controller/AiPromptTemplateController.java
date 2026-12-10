package com.shiwensoft.frame.aigc.controller;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.excel.annotation.RequestExcel;
import com.shiwensoft.frame.common.excel.annotation.ResponseExcel;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.aigc.dto.AiPromptTemplateOptimizeDTO;
import com.shiwensoft.frame.aigc.dto.PreviewDTO;
import com.shiwensoft.frame.aigc.dto.RollbackDTO;
import com.shiwensoft.frame.aigc.entity.AiPromptHistoryEntity;
import com.shiwensoft.frame.aigc.entity.AiPromptTemplateEntity;
import com.shiwensoft.frame.aigc.service.AiPromptTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.http.HttpHeaders;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * AI提示词模板
 *
 * @author lucent
 * @date 2025-11-16 22:48:20
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiPromptTemplate")
@Tag(description = "aiPromptTemplate", name = "AI提示词模板管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiPromptTemplateController {

    private final AiPromptTemplateService aiPromptTemplateService;

    /**
     * 分页查询
     *
     * @param page             分页对象
     * @param aiPromptTemplate AI提示词模板
     * @return 分页数据
     */
    @Operation(summary = "分页查询", description = "分页查询")
    @GetMapping("/page")
    @HasPermission("knowledge_aiPrompt_view")
    public R getAiPromptTemplatePage(@ParameterObject Page page,
                                     @ParameterObject AiPromptTemplateEntity aiPromptTemplate) {
        LambdaQueryWrapper<AiPromptTemplateEntity> wrapper = Wrappers.lambdaQuery();

        // 编码模糊查询
        wrapper.like(StrUtil.isNotBlank(aiPromptTemplate.getCode()),
                AiPromptTemplateEntity::getCode, aiPromptTemplate.getCode());

        // 名称模糊查询
        wrapper.like(StrUtil.isNotBlank(aiPromptTemplate.getName()),
                AiPromptTemplateEntity::getName, aiPromptTemplate.getName());

        // 分类精确查询
        wrapper.eq(StrUtil.isNotBlank(aiPromptTemplate.getCategory()),
                AiPromptTemplateEntity::getCategory, aiPromptTemplate.getCategory());

        // 状态精确查询
        wrapper.eq(aiPromptTemplate.getStatus() != null,
                AiPromptTemplateEntity::getStatus, aiPromptTemplate.getStatus());

        // 系统内置精确查询
        wrapper.eq(StrUtil.isNotBlank(aiPromptTemplate.getSystemFlag()),
                AiPromptTemplateEntity::getSystemFlag, aiPromptTemplate.getSystemFlag());

        return R.ok(aiPromptTemplateService.page(page, wrapper));
    }

    /**
     * 通过条件查询AI提示词模板
     *
     * @param aiPromptTemplate 查询条件
     * @return R 对象列表
     */
    @Operation(summary = "通过条件查询", description = "通过条件查询对象")
    @GetMapping("/details")
    @HasPermission("knowledge_aiPrompt_view")
    public R getDetails(@ParameterObject AiPromptTemplateEntity aiPromptTemplate) {
        return R.ok(aiPromptTemplateService.list(Wrappers.query(aiPromptTemplate)));
    }

    /**
     * 新增AI提示词模板
     *
     * @param aiPromptTemplate AI提示词模板
     * @return R
     */
    @Operation(summary = "新增AI提示词模板", description = "新增AI提示词模板")
    @SysLog("新增AI提示词模板")
    @PostMapping
    @HasPermission("knowledge_aiPrompt_add")
    public R save(@RequestBody AiPromptTemplateEntity aiPromptTemplate) {
        // 语法校验
        aiPromptTemplateService.validateSyntax(aiPromptTemplate.getContent(), aiPromptTemplate.getTemplateType());
        // 新增时设置版本号为1
        if (aiPromptTemplate.getVersion() == null) {
            aiPromptTemplate.setVersion(1);
        }
        return R.ok(aiPromptTemplateService.save(aiPromptTemplate));
    }

    /**
     * 修改AI提示词模板（自动保存历史）
     *
     * @param aiPromptTemplate AI提示词模板
     * @return R
     */
    @Operation(summary = "修改AI提示词模板", description = "修改AI提示词模板")
    @SysLog("修改AI提示词模板")
    @PutMapping
    @HasPermission("knowledge_aiPrompt_edit")
    public R updateById(@RequestBody AiPromptTemplateEntity aiPromptTemplate) {
        // 语法校验
        aiPromptTemplateService.validateSyntax(aiPromptTemplate.getContent(), aiPromptTemplate.getTemplateType());
        String changeDescription = aiPromptTemplate.getChangeDescription();
        if (StrUtil.isBlank(changeDescription)) {
            changeDescription = "更新提示词内容";
        }

        AiPromptTemplateEntity templateEntity = aiPromptTemplateService.getById(aiPromptTemplate);
        aiPromptTemplate.setCode(templateEntity.getCode());
        return R.ok(aiPromptTemplateService.updateWithHistory(aiPromptTemplate, changeDescription));
    }

    /**
     * 通过id删除AI提示词模板
     *
     * @param ids id列表
     * @return R
     */
    @Operation(summary = "通过id删除AI提示词模板", description = "通过id删除AI提示词模板")
    @SysLog("通过id删除AI提示词模板")
    @DeleteMapping
    @HasPermission("knowledge_aiPrompt_del")
    public R removeById(@RequestBody Long[] ids) {
        // 校验是否包含系统内置记录
        List<Long> idList = CollUtil.toList(ids);
        long systemCount = aiPromptTemplateService.count(
                Wrappers.lambdaQuery(AiPromptTemplateEntity.class)
                        .in(AiPromptTemplateEntity::getId, idList)
                        .eq(AiPromptTemplateEntity::getSystemFlag, "1")
        );

        if (systemCount > 0) {
            return R.failed("操作失败：不允许删除系统内置模板");
        }

        return R.ok(aiPromptTemplateService.removeBatchByIds(idList));
    }

    /**
     * 导出excel 表格
     *
     * @param aiPromptTemplate 查询条件
     * @param ids              导出指定ID
     * @return excel 文件流
     */
    @ResponseExcel
    @GetMapping("/export")
    @HasPermission("knowledge_aiPrompt_export")
    public List<AiPromptTemplateEntity> exportExcel(AiPromptTemplateEntity aiPromptTemplate, Long[] ids) {
        return aiPromptTemplateService.list(Wrappers.lambdaQuery(aiPromptTemplate)
                .in(ArrayUtil.isNotEmpty(ids), AiPromptTemplateEntity::getId, ids));
    }

    /**
     * 导入excel 表
     *
     * @param aiPromptTemplateList 对象实体列表
     * @param bindingResult        错误信息列表
     * @return ok fail
     */
    @PostMapping("/import")
    @HasPermission("knowledge_aiPrompt_export")
    public R importExcel(@RequestExcel List<AiPromptTemplateEntity> aiPromptTemplateList,
                         BindingResult bindingResult) {
        return R.ok(aiPromptTemplateService.saveBatch(aiPromptTemplateList));
    }

    // ============================= 新增版本控制接口 =============================

    /**
     * 获取版本历史
     *
     * @param code 提示词编码
     * @return 历史版本列表
     */
    @Operation(summary = "获取版本历史", description = "获取版本历史")
    @GetMapping("/history/{code}")
    @HasPermission("knowledge_aiPrompt_view")
    public R<List<AiPromptHistoryEntity>> listHistory(@PathVariable String code) {
        return R.ok(aiPromptTemplateService.listHistory(code));
    }

    /**
     * 版本回滚
     *
     * @param dto 回滚请求
     * @return R
     */
    @Operation(summary = "版本回滚", description = "版本回滚")
    @SysLog("回滚提示词版本")
    @PostMapping("/rollback")
    @HasPermission("knowledge_aiPrompt_del")
    public R<Boolean> rollback(@RequestBody RollbackDTO dto) {
        return R.ok(aiPromptTemplateService.rollbackToVersion(dto.getTemplateId(), dto.getTargetVersion(),
                dto.getChangeDescription()));
    }

    /**
     * 预览渲染结果
     *
     * @param dto 预览请求
     * @return 渲染后的内容
     */
    @Operation(summary = "预览渲染", description = "预览渲染")
    @PostMapping("/preview")
    @HasPermission("knowledge_aiPrompt_view")
    public R<String> preview(@RequestBody PreviewDTO dto) {
        return R.ok(aiPromptTemplateService.preview(dto.getContent(), dto.getTemplateType(), dto.getParams()));
    }

    /**
     * 使用AI优化提示词模板
     * <p>
     * 调用大模型对提示词模板进行优化，同时保护模板变量不被修改
     *
     * @param dto 包含原始模板内容的请求对象
     * @return 优化后的模板内容
     */
    @Operation(summary = "优化提示词模板", description = "使用AI优化提示词模板内容，保留模板变量")
    @SysLog("优化提示词模板")
    @PostMapping("/optimize")
    @HasPermission("knowledge_aiPrompt_edit")
    public R<String> optimizeTemplate(@RequestBody AiPromptTemplateOptimizeDTO dto) {
        return R.ok(aiPromptTemplateService.optimizeTemplate(dto));
    }

    /**
     * 刷新缓存
     *
     * @return R
     */
    @Operation(summary = "刷新缓存", description = "刷新提示词模板缓存")
    @SysLog("刷新提示词缓存")
    @PostMapping("/cache/refresh")
    @HasPermission("knowledge_aiPrompt_del")
    @CacheEvict(value = "prompt:template", allEntries = true)
    public R<Void> refreshCache() {
        return R.ok();
    }

}
