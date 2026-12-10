package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.aigc.dto.*;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.common.core.util.R;

import java.util.List;
import java.util.Map;

/**
 * AI聊天记录服务接口 管理AI对话的历史记录、数据标注和训练样本
 */
public interface AiChatRecordService extends IService<AiChatRecordEntity> {

    /**
     * 分页查询聊天记录，按查询条件过滤并关联数据集名称
     *
     * @param page         分页对象
     * @param aiChatRecord 查询条件
     * @return 分页聊天记录列表
     */
    Page getAiChatRecordPage(Page page, AiChatRecordEntity aiChatRecord);

	/**
	 * 保存聊天记录 记录用户与AI的每次对话内容，用于历史查询和模型优化
	 * @param map 上下文参数，包含会话ID、用户信息等
	 * @param text 对话文本内容
	 * @param llmFlag LLM标志，true表示AI回复，false表示用户输入
	 */
	void saveRecord(Map<Object, Object> map, String text, boolean llmFlag);

	/**
	 * 保存Embedding调用记录
	 * @param map 上下文参数，包含用户信息、模型名称等
	 * @param inputText 输入文本（多个文本拼接，超长截断）
	 * @param success 是否成功
	 */
	void saveEmbeddingRecord(Map<Object, Object> map, String inputText, boolean success);

	/**
	 * 更新并标注聊天记录 对历史对话进行质量标注，用于模型训练和优化
	 * @param aiChatRecord 包含更新内容和标注信息的聊天记录实体
	 * @return 操作结果
	 */
	R updateAndStandardRecord(AiChatRecordEntity aiChatRecord);

	/**
	 * 批量删除聊天记录及其标注 同时删除聊天记录和相关的标注数据
	 * @param ids 需要删除的记录ID数组
	 * @return 操作结果
	 */
	R removeRecordAndStandardByIds(Long[] ids);

    /**
     * 查询当前用户当前知识库最近会话聊天记录
     *
     * @param datasetId 知识库ID
     * @param size      查询数量
     * @return 最近会话聊天记录
     */
    List<AiChatRecordEntity> listRecentConversations(Long datasetId, Integer size);

    /**
     * 查询当前用户指定会话的聊天记录
     *
     * @param conversationId 会话ID
     * @return 会话聊天记录
     */
    List<AiChatRecordEntity> listConversationRecords(String conversationId);

    /**
     * 删除当前用户指定会话的聊天记录，并清理对应会话记忆
     *
     * @param conversationId 会话ID
     * @return 删除记录数量
     */
    int deleteConversationRecords(String conversationId);

    /**
     * 清空当前用户当前知识库的会话聊天记录，并清理对应会话记忆
     *
     * @param datasetId 知识库ID
     * @return 删除记录数量
     */
    int clearConversationRecords(Long datasetId);

	// ==================== Dashboard统计分析接口 ====================

	/**
	 * 获取Dashboard核心指标概览
	 * @param params 日期范围查询参数
	 * @return 核心指标概览数据
	 */
	DashboardOverviewVO getDashboardOverview(DateRangeDTO params);

	/**
	 * 获取Token使用趋势
	 * @param params 日期范围查询参数
	 * @return Token趋势数据
	 */
	TokenTrendVO getTokenTrend(DateRangeDTO params);

	/**
	 * 获取用户活跃度排行榜
	 * @param params 日期范围查询参数
	 * @param limit 返回记录数量限制
	 * @param orderBy 排序字段（chats-按对话数，tokens-按Token数）
	 * @return 用户排名数据
	 */
	UserRankingVO getUserRanking(DateRangeDTO params, Integer limit, String orderBy);

	/**
	 * 获取AI模型使用分布统计
	 * @param params 日期范围查询参数
	 * @return 模型分布数据
	 */
	ModelDistributionVO getModelDistribution(DateRangeDTO params);

	/**
	 * 获取LLM调用状态分布统计
	 * @param params 日期范围查询参数
	 * @return LLM状态分布数据
	 */
	LLMStatusVO getLLMStatus(DateRangeDTO params);

	/**
	 * 获取知识库使用统计
	 * @param params 日期范围查询参数
	 * @return 知识库使用统计数据
	 */
	DatasetUsageVO getDatasetUsage(DateRangeDTO params);

	/**
	 * 获取时段活跃度热力图数据
	 * @param params 日期范围查询参数
	 * @return 热力图数据
	 */
	HeatmapVO getHeatmapData(DateRangeDTO params);

	/**
	 * 获取响应时间分布统计
	 * @param params 日期范围查询参数
	 * @return 响应时间分布数据
	 */
	ResponseTimeVO getResponseTime(DateRangeDTO params);

	/**
	 * 获取Token配额类型分布趋势
	 * @param params 日期范围查询参数
	 * @return Token类型分布数据
	 */
	TokenTypeVO getTokenTypeDistribution(DateRangeDTO params);

	/**
	 * 获取网络搜索使用情况统计
	 * @param params 日期范围查询参数
	 * @return 网络搜索使用数据
	 */
	WebSearchUsageVO getWebSearchUsage(DateRangeDTO params);

}
