package com.shiwensoft.frame.aigc.controller;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.aigc.entity.AiProofreadCheckDimensionEntity;
import com.shiwensoft.frame.aigc.service.AiProofreadCheckDimensionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

/**
 * AI校对检查维度管理控制器
 * <p>
 * 负责管理AI文档校对的检查维度体系,包括维度的增删改查、树形结构展示。
 * 检查维度用于定义校对过程中需要关注的各个方面,如格式规范、内容准确性、语言表述等。
 * 支持层级化的维度管理,形成树形结构以便于分类组织。
 * </p>
 *
 * @author lucent
 * @date 2025-11-16 22:48:19
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiProofreadCheckDimension")
@Tag(description = "aiProofreadCheckDimension", name = "AI校对检查维度管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiProofreadCheckDimensionController {

    private final AiProofreadCheckDimensionService aiProofreadCheckDimensionService;

    /**
     * 分页查询检查维度列表
     * <p>
     * 支持分页查询所有检查维度数据,适用于列表展示场景
     * </p>
     *
     * @param page                      分页对象,包含当前页码和每页大小
     * @param aiProofreadCheckDimension 查询条件对象,用于条件过滤
     * @return 分页结果,包含检查维度列表和分页信息
     */
    @Operation(summary = "分页查询", description = "分页查询")
    @GetMapping("/page")
    @HasPermission("knowledge_dimension_view")
    public R getAiProofreadCheckDimensionPage(@ParameterObject Page page, @ParameterObject AiProofreadCheckDimensionEntity aiProofreadCheckDimension) {
        LambdaQueryWrapper<AiProofreadCheckDimensionEntity> wrapper = Wrappers.lambdaQuery();
        return R.ok(aiProofreadCheckDimensionService.page(page, wrapper));
    }


    /**
     * 通过条件查询检查维度详情列表
     * <p>
     * 根据提供的查询条件,返回符合条件的所有检查维度对象,不分页
     * </p>
     *
     * @param aiProofreadCheckDimension 查询条件对象,支持多字段组合查询
     * @return 符合条件的检查维度对象列表
     */
    @Operation(summary = "通过条件查询", description = "通过条件查询对象")
    @GetMapping("/details")
    @HasPermission("knowledge_dimension_view")
    public R getDetails(@ParameterObject AiProofreadCheckDimensionEntity aiProofreadCheckDimension) {
        return R.ok(aiProofreadCheckDimensionService.list(Wrappers.query(aiProofreadCheckDimension)));
    }

    /**
     * 获取检查维度的树形结构
     * <p>
     * 返回层级化组织的维度树,用于前端树形控件展示。
     * 支持父子级关系展示,便于理解维度之间的层级关系
     * </p>
     *
     * @return 树形结构的维度数据
     */
    @Operation(summary = "树形结构", description = "查询维度树")
    @GetMapping("/tree")
    public R getDimensionTree() {
        return R.ok(aiProofreadCheckDimensionService.listDimensionTree());
    }

    /**
     * 新增检查维度
     * <p>
     * 创建新的校对检查维度,支持设置维度名称、描述、父级维度等信息。
     * 操作会被记录到系统日志中
     * </p>
     *
     * @param aiProofreadCheckDimension 待新增的检查维度对象
     * @return 操作结果,成功返回true
     */
    @Operation(summary = "新增AI校对检查维度", description = "新增AI校对检查维度")
    @SysLog("新增AI校对检查维度")
    @PostMapping
    @HasPermission("knowledge_dimension_add")
    public R save(@RequestBody AiProofreadCheckDimensionEntity aiProofreadCheckDimension) {
        return R.ok(aiProofreadCheckDimensionService.save(aiProofreadCheckDimension));
    }

    /**
     * 修改检查维度信息
     * <p>
     * 根据ID更新检查维度的相关信息,支持修改维度名称、描述、父级关系等。
     * 操作会被记录到系统日志中
     * </p>
     *
     * @param aiProofreadCheckDimension 包含更新信息的检查维度对象,必须包含ID
     * @return 操作结果,成功返回true
     */
    @Operation(summary = "修改AI校对检查维度", description = "修改AI校对检查维度")
    @SysLog("修改AI校对检查维度")
    @PutMapping
    @HasPermission("knowledge_dimension_edit")
    public R updateById(@RequestBody AiProofreadCheckDimensionEntity aiProofreadCheckDimension) {
        return R.ok(aiProofreadCheckDimensionService.updateById(aiProofreadCheckDimension));
    }

    /**
     * 批量删除检查维度
     * <p>
     * 根据ID列表批量删除检查维度。
     * 注意:删除父级维度时需要确保没有子级维度,否则可能导致数据孤立。
     * 操作会被记录到系统日志中
     * </p>
     *
     * @param ids 待删除的检查维度ID数组
     * @return 操作结果,成功返回true
     */
    @Operation(summary = "通过id删除AI校对检查维度", description = "通过id删除AI校对检查维度")
    @SysLog("通过id删除AI校对检查维度")
    @DeleteMapping
    @HasPermission("knowledge_dimension_del")
    public R removeById(@RequestBody Long[] ids) {
        return R.ok(aiProofreadCheckDimensionService.removeBatchByIds(CollUtil.toList(ids)));
    }
}
