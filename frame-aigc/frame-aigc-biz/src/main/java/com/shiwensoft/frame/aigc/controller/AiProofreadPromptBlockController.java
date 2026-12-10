package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.excel.annotation.RequestExcel;
import com.shiwensoft.frame.common.excel.annotation.ResponseExcel;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.aigc.entity.AiProofreadPromptBlockEntity;
import com.shiwensoft.frame.aigc.service.AiProofreadPromptBlockService;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * AI校对提示块管理控制器
 * <p>
 * 负责管理AI校对过程中使用的提示词模块(Prompt Block)。
 * 提示块是预定义的提示词片段,用于组装完整的AI校对指令。
 * 通过模块化管理提示词,可以灵活组合不同的校对规则,提高提示词的可维护性和复用性。
 * </p>
 *
 * <p>应用场景：</p>
 * <ul>
 *   <li>定义不同维度的校对规则提示词</li>
 *   <li>组装完整的AI校对指令</li>
 *   <li>统一管理和更新提示词内容</li>
 *   <li>支持提示词的版本化管理</li>
 * </ul>
 *
 * @author lucent
 * @date 2025-11-16 22:48:18
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiProofreadPromptBlock")
@Tag(description = "aiProofreadPromptBlock", name = "AI校对提示块管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiProofreadPromptBlockController {

    private final AiProofreadPromptBlockService aiProofreadPromptBlockService;

    /**
     * 分页查询提示块列表
     * <p>
     * 支持分页查询所有提示块数据,适用于列表展示场景
     * </p>
     *
     * @param page                   分页对象,包含当前页码和每页大小
     * @param aiProofreadPromptBlock 查询条件对象,用于条件过滤
     * @return 分页结果,包含提示块列表和分页信息
     */
    @Operation(summary = "分页查询", description = "分页查询")
    @GetMapping("/page")
    @HasPermission("knowledge_dimension_view")
    public R getAiProofreadPromptBlockPage(@ParameterObject Page page, @ParameterObject AiProofreadPromptBlockEntity aiProofreadPromptBlock) {
        LambdaQueryWrapper<AiProofreadPromptBlockEntity> wrapper = Wrappers.lambdaQuery();
        return R.ok(aiProofreadPromptBlockService.page(page, wrapper));
    }


    /**
     * 通过条件查询提示块详情列表
     * <p>
     * 根据提供的查询条件,返回符合条件的所有提示块对象,不分页
     * </p>
     *
     * @param aiProofreadPromptBlock 查询条件对象,支持多字段组合查询
     * @return 符合条件的提示块对象列表
     */
    @Operation(summary = "通过条件查询", description = "通过条件查询对象")
    @GetMapping("/details")
    @HasPermission("knowledge_dimension_view")
    public R getDetails(@ParameterObject AiProofreadPromptBlockEntity aiProofreadPromptBlock) {
        return R.ok(aiProofreadPromptBlockService.list(Wrappers.query(aiProofreadPromptBlock)));
    }

    /**
     * 新增提示块
     * <p>
     * 创建新的提示块,包含提示词内容、分类、描述等信息。
     * 操作会被记录到系统日志中
     * </p>
     *
     * @param aiProofreadPromptBlock 待新增的提示块对象
     * @return 操作结果,成功返回true
     */
    @Operation(summary = "新增AI校对提示块", description = "新增AI校对提示块")
    @SysLog("新增AI校对提示块")
    @PostMapping
    @HasPermission("knowledge_dimension_add")
    public R save(@RequestBody AiProofreadPromptBlockEntity aiProofreadPromptBlock) {
        return R.ok(aiProofreadPromptBlockService.save(aiProofreadPromptBlock));
    }

    /**
     * 修改提示块信息
     * <p>
     * 更新提示块的内容、分类、描述等信息。
     * 操作会被记录到系统日志中
     * </p>
     *
     * @param aiProofreadPromptBlock 包含更新信息的提示块对象,必须包含ID
     * @return 操作结果,成功返回true
     */
    @Operation(summary = "修改AI校对提示块", description = "修改AI校对提示块")
    @SysLog("修改AI校对提示块")
    @PutMapping
    @HasPermission("knowledge_dimension_edit")
    public R updateById(@RequestBody AiProofreadPromptBlockEntity aiProofreadPromptBlock) {
        return R.ok(aiProofreadPromptBlockService.updateById(aiProofreadPromptBlock));
    }

    /**
     * 批量删除提示块
     * <p>
     * 根据ID列表批量删除提示块记录。
     * 注意:删除前应确认该提示块未被其他配置引用。
     * 操作会被记录到系统日志中
     * </p>
     *
     * @param ids 待删除的提示块ID数组
     * @return 操作结果,成功返回true
     */
    @Operation(summary = "通过id删除AI校对提示块", description = "通过id删除AI校对提示块")
    @SysLog("通过id删除AI校对提示块")
    @DeleteMapping
    @HasPermission("knowledge_dimension_del")
    public R removeById(@RequestBody Long[] ids) {
        return R.ok(aiProofreadPromptBlockService.removeBatchByIds(CollUtil.toList(ids)));
    }


    /**
     * 导出提示块数据到Excel
     * <p>
     * 支持按条件查询或指定ID列表导出提示块数据。
     * 返回的数据会被自动转换为Excel格式供下载
     * </p>
     *
     * @param aiProofreadPromptBlock 查询条件对象,用于筛选要导出的数据
     * @param ids                    指定要导出的提示块ID数组,如果提供则只导出这些ID的数据
     * @return Excel文件流,���含提示块数据
     */
    @ResponseExcel
    @GetMapping("/export")
    @HasPermission("knowledge_dimension_export")
    public List<AiProofreadPromptBlockEntity> exportExcel(AiProofreadPromptBlockEntity aiProofreadPromptBlock, Long[] ids) {
        return aiProofreadPromptBlockService.list(Wrappers.lambdaQuery(aiProofreadPromptBlock).in(ArrayUtil.isNotEmpty(ids), AiProofreadPromptBlockEntity::getId, ids));
    }

    /**
     * 从Excel导入提示块数据
     * <p>
     * 批量导入提示块数据,Excel文件会被自动解析为实体对象列表。
     * 支持数据校验,如果存在校验错误会通过bindingResult返回
     * </p>
     *
     * @param aiProofreadPromptBlockList Excel解析后的提示块对象列表
     * @param bindingResult              数据绑定和校验结果,包含可能的错误信息
     * @return 操作结果,成功返回true,失败返回错误信息
     */
    @PostMapping("/import")
    @HasPermission("knowledge_dimension_export")
    public R importExcel(@RequestExcel List<AiProofreadPromptBlockEntity> aiProofreadPromptBlockList, BindingResult bindingResult) {
        return R.ok(aiProofreadPromptBlockService.saveBatch(aiProofreadPromptBlockList));
    }
}
