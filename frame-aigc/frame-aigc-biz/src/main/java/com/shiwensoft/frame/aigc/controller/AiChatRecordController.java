package com.shiwensoft.frame.aigc.controller;

import cn.hutool.core.util.ArrayUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.service.AiChatRecordService;
import com.shiwensoft.frame.common.core.util.R;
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

/**
 * AI聊天记录控制器 管理AI聊天对话记录，包括用户提问、AI回答、数据集关联等信息的维护
 *
 * @author pig
 * @date 2024-07-03 12:39:32
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiChatRecord")
@Tag(description = "aiChatRecord", name = "聊天记录管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiChatRecordController {

    private final AiChatRecordService aiChatRecordService;

    /**
     * 分页查询聊天记录 支持按用户名、问题文本、标准问题标识、大模型标识、数据集等条件筛选 查询结果包含关联的数据集名称
     *
     * @param page         分页对象
     * @param aiChatRecord 查询条件
     * @return 分页聊天记录列表
     */
    @Operation(summary = "分页查询", description = "分页查询")
    @GetMapping("/page")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getAiChatRecordPage(@ParameterObject Page page, @ParameterObject AiChatRecordEntity aiChatRecord) {
        return R.ok(aiChatRecordService.getAiChatRecordPage(page, aiChatRecord));
    }

    /**
     * 查询聊天记录详情 根据记录ID获取单条聊天记录的详细信息
     *
     * @param id 记录ID
     * @return 聊天记录详情
     */
    @Operation(summary = "通过id查询", description = "通过id查询")
    @GetMapping("/{id}")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getById(@PathVariable("id") Long id) {
        return R.ok(aiChatRecordService.getById(id));
    }

    /**
     * 查询当前用户最近聊天记录 用于聊天页面本地历史为空时兜底恢复左侧会话列表
     *
     * @param datasetId 知识库ID
     * @param size      查询数量
     * @return 当前用户最近聊天记录
     */
    @Operation(summary = "查询当前用户最近聊天记录", description = "查询当前用户最近聊天记录")
    @GetMapping("/conversation/recent")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getRecentConversations(@RequestParam Long datasetId,
                                    @RequestParam(defaultValue = "50") Integer size) {
        return R.ok(aiChatRecordService.listRecentConversations(datasetId, size));
    }

    /**
     * 清空当前用户当前知识库的会话聊天记录 同步清理聊天记录和对应会话记忆
     *
     * @param datasetId 知识库ID
     * @return 删除记录数量
     */
    @Operation(summary = "清空当前用户会话聊天记录", description = "清空当前用户会话聊天记录")
    @DeleteMapping("/conversation/clear")
    @HasPermission("knowledge_aiChatRecord_del")
    public R clearConversationRecords(@RequestParam Long datasetId) {
        return R.ok(aiChatRecordService.clearConversationRecords(datasetId));
    }

    /**
     * 删除当前用户指定会话的聊天记录 同步清理聊天记录和对应会话记忆
     *
     * @param conversationId 会话ID
     * @return 删除记录数量
     */
    @Operation(summary = "删除当前用户会话聊天记录", description = "删除当前用户会话聊天记录")
    @DeleteMapping("/conversation/{conversationId}")
    @HasPermission("knowledge_aiChatRecord_del")
    public R deleteConversationRecords(@PathVariable String conversationId) {
        return R.ok(aiChatRecordService.deleteConversationRecords(conversationId));
    }

    /**
     * 查询当前用户指定会话的聊天记录 用于聊天页面点击后台历史会话时恢复消息列表
     *
     * @param conversationId 会话ID
     * @return 会话聊天记录
     */
    @Operation(summary = "查询当前用户会话聊天记录", description = "查询当前用户会话聊天记录")
    @GetMapping("/conversation/{conversationId}")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getConversationRecords(@PathVariable String conversationId) {
        return R.ok(aiChatRecordService.listConversationRecords(conversationId));
    }

    /**
     * 新增聊天记录 保存新的AI聊天对话记录
     *
     * @param aiChatRecord 聊天记录实体
     * @return 保存结果
     */
    @Operation(summary = "新增聊天记录", description = "新增聊天记录")
    @SysLog("新增聊天记录")
    @PostMapping
    @HasPermission("knowledge_aiChatRecord_add")
    public R save(@RequestBody AiChatRecordEntity aiChatRecord) {
        return R.ok(aiChatRecordService.save(aiChatRecord));
    }

    /**
     * 修改聊天记录 更新聊天记录信息，包括标准问题等关联数据
     *
     * @param aiChatRecord 聊天记录实体
     * @return 更新结果
     */
    @Operation(summary = "修改聊天记录", description = "修改聊天记录")
    @SysLog("修改聊天记录")
    @PutMapping
    @HasPermission("knowledge_aiChatRecord_edit")
    public R updateById(@Valid @RequestBody AiChatRecordEntity aiChatRecord) {
        return aiChatRecordService.updateAndStandardRecord(aiChatRecord);
    }

    /**
     * 批量删除聊天记录 根据ID列表删除聊天记录及其关联的标准问题数据
     *
     * @param ids 记录ID数组
     * @return 删除结果
     */
    @Operation(summary = "通过id删除聊天记录", description = "通过id删除聊天记录")
    @SysLog("通过id删除聊天记录")
    @DeleteMapping
    @HasPermission("knowledge_aiChatRecord_del")
    public R removeById(@RequestBody Long[] ids) {
        return aiChatRecordService.removeRecordAndStandardByIds(ids);
    }

    /**
     * 导出聊天记录Excel 根据查询条件或指定ID导出聊天记录到Excel文件
     *
     * @param aiChatRecord 查询条件
     * @param ids          指定导出的记录ID数组（可选）
     * @return 聊天记录列表
     */
    @ResponseExcel
    @GetMapping("/export")
    @HasPermission("knowledge_aiChatRecord_export")
    public List<AiChatRecordEntity> export(AiChatRecordEntity aiChatRecord, Long[] ids) {
        return aiChatRecordService.list(
                Wrappers.lambdaQuery(aiChatRecord).in(ArrayUtil.isNotEmpty(ids), AiChatRecordEntity::getRecordId, ids));
    }

    // ==================== Dashboard统计分析接口 ====================

    /**
     * 获取Dashboard核心指标概览 包含总对话数、总Token消耗、活跃用户数、平均响应时间及其增长率
     *
     * @param params 日期范围查询参数
     * @return 核心指标概览数据
     */
    @Operation(summary = "Dashboard核心指标概览", description = "获取Dashboard核心指标概览")
    @GetMapping("/dashboard/overview")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getDashboardOverview(@ParameterObject com.shiwensoft.frame.aigc.dto.DateRangeDTO params) {
        return R.ok(aiChatRecordService.getDashboardOverview(params));
    }

    /**
     * 获取Token使用趋势 展示promptTokens、completionTokens、totalTokens的时间变化
     *
     * @param params 日期范围查询参数
     * @return Token趋势数据
     */
    @Operation(summary = "Token使用趋势", description = "获取Token使用趋势")
    @GetMapping("/dashboard/token-trend")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getTokenTrend(@ParameterObject com.shiwensoft.frame.aigc.dto.DateRangeDTO params) {
        return R.ok(aiChatRecordService.getTokenTrend(params));
    }

    /**
     * 获取用户活跃度排行榜 Top N用户按对话次数或Token消耗排序
     *
     * @param params  日期范围查询参数
     * @param limit   返回记录数量限制（默认10）
     * @param orderBy 排序字段（chats-按对话数，tokens-按Token数，默认chats）
     * @return 用户排名数据
     */
    @Operation(summary = "用户活跃度排行榜", description = "获取用户活跃度排行榜")
    @GetMapping("/dashboard/user-ranking")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getUserRanking(@ParameterObject com.shiwensoft.frame.aigc.dto.DateRangeDTO params,
                            @RequestParam(required = false, defaultValue = "10") Integer limit,
                            @RequestParam(required = false, defaultValue = "chats") String orderBy) {
        return R.ok(aiChatRecordService.getUserRanking(params, limit, orderBy));
    }

    /**
     * 获取AI模型使用分布统计 统计各模型的调用次数、Token消耗和使用占比
     *
     * @param params 日期范围查询参数
     * @return 模型分布数据
     */
    @Operation(summary = "AI模型使用分布", description = "获取AI模型使用分布统计")
    @GetMapping("/dashboard/model-distribution")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getModelDistribution(@ParameterObject com.shiwensoft.frame.aigc.dto.DateRangeDTO params) {
        return R.ok(aiChatRecordService.getModelDistribution(params));
    }

    /**
     * 获取LLM调用状态分布统计 展示成功、失败、敏感词、受限等各种状态的统计信息
     *
     * @param params 日期范围查询参数
     * @return LLM状态分布数据
     */
    @Operation(summary = "LLM调用状态分布", description = "获取LLM调用状态分布统计")
    @GetMapping("/dashboard/llm-status")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getLLMStatus(@ParameterObject com.shiwensoft.frame.aigc.dto.DateRangeDTO params) {
        return R.ok(aiChatRecordService.getLLMStatus(params));
    }

    /**
     * 获取知识库使用统计 统计各知识库的调用次数和平均匹配度
     *
     * @param params 日期范围查询参数
     * @return 知识库使用统计数据
     */
    @Operation(summary = "知识库使用统计", description = "获取知识库使用统计")
    @GetMapping("/dashboard/dataset-usage")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getDatasetUsage(@ParameterObject com.shiwensoft.frame.aigc.dto.DateRangeDTO params) {
        return R.ok(aiChatRecordService.getDatasetUsage(params));
    }

    /**
     * 获取时段活跃度热力图数据 展示24小时x7天的对话分布
     *
     * @param params 日期范围查询参数
     * @return 热力图数据
     */
    @Operation(summary = "时段活跃度热力图", description = "获取时段活跃度热力图数据")
    @GetMapping("/dashboard/heatmap")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getHeatmapData(@ParameterObject com.shiwensoft.frame.aigc.dto.DateRangeDTO params) {
        return R.ok(aiChatRecordService.getHeatmapData(params));
    }

    /**
     * 获取响应时间分布统计 按模型展示响应时间的统计分布（箱线图）
     *
     * @param params 日期范围查询参数
     * @return 响应时间分布数据
     */
    @Operation(summary = "响应时间分布", description = "获取响应时间分布统计")
    @GetMapping("/dashboard/response-time")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getResponseTime(@ParameterObject com.shiwensoft.frame.aigc.dto.DateRangeDTO params) {
        return R.ok(aiChatRecordService.getResponseTime(params));
    }

    /**
     * 获取Token配额类型分布趋势 展示系统配额Token和用户配额Token的时间分布
     *
     * @param params 日期范围查询参数
     * @return Token类型分布数据
     */
    @Operation(summary = "Token配额类型分布", description = "获取Token配额类型分布趋势")
    @GetMapping("/dashboard/token-type-distribution")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getTokenTypeDistribution(@ParameterObject com.shiwensoft.frame.aigc.dto.DateRangeDTO params) {
        return R.ok(aiChatRecordService.getTokenTypeDistribution(params));
    }

    /**
     * 获取网络搜索使用情况统计 统计使用了网络搜索功能的对话数量及使用率
     *
     * @param params 日期范围查询参数
     * @return 网络搜索使用数据
     */
    @Operation(summary = "网络搜索使用情况", description = "获取网络搜索使用情况统计")
    @GetMapping("/dashboard/web-search-usage")
    @HasPermission("knowledge_aiChatRecord_view")
    public R getWebSearchUsage(@ParameterObject com.shiwensoft.frame.aigc.dto.DateRangeDTO params) {
        return R.ok(aiChatRecordService.getWebSearchUsage(params));
    }

}
