package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import com.shiwensoft.frame.aigc.constant.DocumentTypeEnums;
import com.shiwensoft.frame.aigc.constant.LLMTypeEnums;
import com.shiwensoft.frame.aigc.constant.LLMUseStatusEnums;
import com.shiwensoft.frame.aigc.dto.*;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.mapper.AiChatRecordMapper;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.service.AiChatRecordService;
import com.shiwensoft.frame.aigc.service.ChatService;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.output.Response;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.common.core.constant.CommonConstants.TENANT_ID;

/**
 * AI聊天记录服务实现类
 * <p>
 * 管理用户与AI的对话记录 支持记录存储、更新和数据标注功能 可将优质问答对标注到向量数据库用于后续检索
 *
 * @author pig
 * @date 2026-02-04
 */
@Service
@RequiredArgsConstructor
public class AiChatRecordServiceImpl extends ServiceImpl<AiChatRecordMapper, AiChatRecordEntity>
		implements AiChatRecordService {

	/**
	 * 向量存储服务 用于存储和检索标注的问答对
	 */
	private final EmbeddingStoreService embeddingStoreService;

	/**
	 * 数据集数据访问层
	 */
	private final AiDatasetMapper datasetMapper;

	/**
	 * 模型提供者 用于获取向量化模型
	 */
	private final ModelProvider modelProvider;

    /**
     * 聊天服务 用于清理会话记忆
     */
    private final ChatService chatService;

    /**
     * 分页查询聊天记录，按查询条件过滤并关联数据集名称
     *
     * @param page         分页对象
     * @param aiChatRecord 查询条件
     * @return 分页聊天记录列表
     */
    @Override
    public Page getAiChatRecordPage(Page page, AiChatRecordEntity aiChatRecord) {
        MPJLambdaWrapper<AiChatRecordEntity> wrapper = new MPJLambdaWrapper<AiChatRecordEntity>()
                .selectAll(AiChatRecordEntity.class)
                .selectAs(AiDatasetEntity::getName, AiChatRecordEntity.Fields.datasetName)
                .leftJoin(AiDatasetEntity.class, AiDatasetEntity::getId, AiChatRecordEntity::getDatasetId);
        wrapper.like(StrUtil.isNotBlank(aiChatRecord.getUsername()), AiChatRecordEntity::getUsername,
                aiChatRecord.getUsername());
        wrapper.like(StrUtil.isNotBlank(aiChatRecord.getQuestionText()), AiChatRecordEntity::getQuestionText,
                aiChatRecord.getQuestionText());
        wrapper.eq(StrUtil.isNotBlank(aiChatRecord.getStandardFlag()), AiChatRecordEntity::getStandardFlag,
                aiChatRecord.getStandardFlag());
        wrapper.eq(StrUtil.isNotBlank(aiChatRecord.getLlmFlag()), AiChatRecordEntity::getLlmFlag,
                aiChatRecord.getLlmFlag());
        wrapper.eq(Objects.nonNull(aiChatRecord.getDatasetId()), AiChatRecordEntity::getDatasetId,
                aiChatRecord.getDatasetId());
        wrapper.isNotNull(AiDatasetEntity::getName);
        wrapper.eq(AiChatRecordEntity::getTenantId, TenantContextHolder.getTenantId());
        return page(page, wrapper);
    }

	/**
	 * 保存聊天记录
	 * <p>
	 * 更新已存在的聊天记录，添加AI响应内容 记录用户信息和LLM使用状态
	 * @param map 包含记录ID、IP、用户代理等上下文信息
	 * @param text AI生成的响应文本
	 * @param llmFlag 是否成功使用LLM生成响应
	 */
	@Override
	public void saveRecord(Map<Object, Object> map, String text, boolean llmFlag) {
		Long messageKey = MapUtil.getLong(map, AiChatRecordEntity.Fields.recordId);
		AiChatRecordEntity recordEntity = baseMapper.selectById(messageKey);
		if (Objects.isNull(recordEntity)) {
			return;
		}
		recordEntity.setAnswerText(text);
		recordEntity.setLlmFlag(llmFlag ? LLMUseStatusEnums.USED.getStatus() : LLMUseStatusEnums.FAILED.getStatus());

		String ip = MapUtil.getStr(map, AiChatRecordEntity.Fields.ip);
		String userAgent = MapUtil.getStr(map, AiChatRecordEntity.Fields.userAgent);
		String username = MapUtil.getStr(map, AiChatRecordEntity.Fields.username);
		Long useTime = MapUtil.getLong(map, AiChatRecordEntity.Fields.useTime);

		recordEntity.setIp(ip);
		recordEntity.setUserAgent(userAgent);
		recordEntity.setUsername(username);
		recordEntity.setUseTime(useTime);
        recordEntity.setLlmType(LLMTypeEnums.CHAT.getType());
        baseMapper.updateById(recordEntity);
	}

	/**
	 * 保存Embedding调用记录
	 * <p>
	 * 创建新的聊天记录，用于记录 embedding 调用
	 * 与 saveRecord 不同，这里是创建新记录而非更新
	 * @param map 上下文参数
	 * @param inputText 输入文本
	 * @param success 是否成功
	 */
	@Override
	public void saveEmbeddingRecord(Map<Object, Object> map, String inputText, boolean success) {
		AiChatRecordEntity recordEntity = new AiChatRecordEntity();

		// 设置基础信息
		recordEntity.setQuestionText(inputText);
		recordEntity.setLlmType(LLMTypeEnums.EMBEDDING.getType());
		recordEntity.setLlmFlag(success ? LLMUseStatusEnums.USED.getStatus() : LLMUseStatusEnums.FAILED.getStatus());

		// 从 map 中提取上下文信息
		String ip = MapUtil.getStr(map, AiChatRecordEntity.Fields.ip);
		String userAgent = MapUtil.getStr(map, AiChatRecordEntity.Fields.userAgent);
		String username = MapUtil.getStr(map, AiChatRecordEntity.Fields.username);
		String modelName = MapUtil.getStr(map, AiChatRecordEntity.Fields.modelName);
		Long useTime = MapUtil.getLong(map, AiChatRecordEntity.Fields.useTime);
		Long tenantId = MapUtil.getLong(map, TENANT_ID, 1L);

		recordEntity.setIp(ip);
		recordEntity.setUserAgent(userAgent);
		recordEntity.setUsername(username);
		recordEntity.setModelName(modelName);
		recordEntity.setUseTime(useTime);
		recordEntity.setTenantId(tenantId);
		recordEntity.setCreateBy(username);

		TenantBroker.runAs(tenantId, t -> {
			baseMapper.insert(recordEntity);
		});
	}

	/**
	 * 更新并标注聊天记录
	 * <p>
	 * 支持将优质问答对标注到向量数据库 用于后续的相似问题检索和答案推荐 如果取消标注，会从向量库中删除对应记录
	 * @param aiChatRecord 包含更新内容和标注状态的聊天记录
	 * @return 操作结果
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R updateAndStandardRecord(AiChatRecordEntity aiChatRecord) {
		AiDatasetEntity aiDatasetEntity = datasetMapper.selectById(aiChatRecord.getDatasetId());
		// 如果存在向量ID，先删除旧的向量记录
		if (StrUtil.isNotBlank(aiChatRecord.getQdrantId())) {
			embeddingStoreService.delete(aiDatasetEntity.getCollectionName(), List.of(aiChatRecord.getQdrantId()));
		}

		DimensionAwareEmbeddingModel embeddingModel = modelProvider
			.getEmbeddingModel(aiDatasetEntity.getEmbeddingModel());
		// 如果开启标注，将问答对向量化后存入向量库
		if (YesNoEnum.YES.getCode().equals(aiChatRecord.getStandardFlag())) {
			Response<Embedding> embeddingResponse = embeddingModel.embed(aiChatRecord.getQuestionText());
			String qdrantId = embeddingStoreService.embeddingStore(aiDatasetEntity.getCollectionName())
				.add(embeddingResponse.content(),
						TextSegment.textSegment(aiChatRecord.getQuestionText(),
								new Metadata(Map.of(DocumentTypeEnums.Fields.type, DocumentTypeEnums.QUESTION.getType(),
										AiChatRecordEntity.Fields.datasetId, aiChatRecord.getDatasetId().toString(),
										AiChatRecordEntity.Fields.answerText, aiChatRecord.getAnswerText(),
										AiChatRecordEntity.Fields.recordId, aiChatRecord.getRecordId().toString()))));
			aiChatRecord.setQdrantId(qdrantId);
		}

		// 更新数据
		baseMapper.updateById(aiChatRecord);
		return R.ok();
	}

	/**
	 * 批量删除聊天记录和标注
	 * <p>
	 * 删除指定的聊天记录 同时从向量库中删除对应的标注数据 支持事务，确保数据一致性
	 * @param ids 要删除的记录ID数组
	 * @return 操作结果
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R removeRecordAndStandardByIds(Long[] ids) {
		baseMapper.selectByIds(CollUtil.toList(ids)).forEach(aiChatRecordEntity -> {
			AiDatasetEntity aiDatasetEntity = datasetMapper.selectById(aiChatRecordEntity.getDatasetId());
			if (StrUtil.isNotBlank(aiChatRecordEntity.getQdrantId())) {
				embeddingStoreService.delete(aiDatasetEntity.getCollectionName(),
						List.of(aiChatRecordEntity.getQdrantId()));
			}
		});
		baseMapper.deleteByIds(CollUtil.toList(ids));
        return R.ok();
    }

    /**
     * 查询当前用户当前知识库最近会话聊天记录
     *
     * @param datasetId 知识库ID
     * @param size      查询数量
     * @return 最近会话聊天记录
     */
    @Override
    public List<AiChatRecordEntity> listRecentConversations(Long datasetId, Integer size) {
        String username = SecurityUtils.getUser().getUsername();
        int limit = Math.max(1, Math.min(Objects.requireNonNullElse(size, 50), 100));
        return baseMapper.selectList(Wrappers.<AiChatRecordEntity>lambdaQuery()
                .eq(AiChatRecordEntity::getUsername, username)
                .eq(AiChatRecordEntity::getTenantId, TenantContextHolder.getTenantId())
                .eq(AiChatRecordEntity::getDatasetId, datasetId)
                .isNotNull(AiChatRecordEntity::getConversationId)
                .orderByDesc(AiChatRecordEntity::getCreateTime)
                .last("limit " + limit));
    }

    /**
     * 查询当前用户指定会话的聊天记录
     *
     * @param conversationId 会话ID
     * @return 会话聊天记录
     */
    @Override
    public List<AiChatRecordEntity> listConversationRecords(String conversationId) {
        String username = SecurityUtils.getUser().getUsername();
        return baseMapper.selectList(Wrappers.<AiChatRecordEntity>lambdaQuery()
                .eq(AiChatRecordEntity::getUsername, username)
                .eq(AiChatRecordEntity::getTenantId, TenantContextHolder.getTenantId())
                .eq(AiChatRecordEntity::getConversationId, conversationId)
                .orderByAsc(AiChatRecordEntity::getCreateTime));
    }

    /**
     * 删除当前用户指定会话的聊天记录，并清理对应会话记忆
     *
     * @param conversationId 会话ID
     * @return 删除记录数量
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteConversationRecords(String conversationId) {
        if (StrUtil.isBlank(conversationId)) {
            return 0;
        }

        String username = SecurityUtils.getUser().getUsername();
        List<String> conversationIds = buildConversationRecordIds(conversationId);
        List<AiChatRecordEntity> records = baseMapper.selectList(Wrappers.<AiChatRecordEntity>lambdaQuery()
                .eq(AiChatRecordEntity::getUsername, username)
                .eq(AiChatRecordEntity::getTenantId, TenantContextHolder.getTenantId())
                .in(AiChatRecordEntity::getConversationId, conversationIds));

        int count = removeConversationRecords(records);
        chatService.clearMemory(conversationId);
        return count;
    }

    /**
     * 生成需要按同一前端会话删除的聊天记录会话ID
     *
     * @param conversationId 前端会话ID
     * @return 普通会话ID和AI Flow节点前缀会话ID
     */
    private List<String> buildConversationRecordIds(String conversationId) {
        return List.of(
                conversationId,
                AiFlowNodeConstants.LLM + conversationId,
                AiFlowNodeConstants.RAG + conversationId,
                AiFlowNodeConstants.MCP + conversationId,
                AiFlowNodeConstants.STRUCTURED + conversationId,
                AiFlowNodeConstants.QUESTION + conversationId,
                AiFlowNodeConstants.SKILLS + conversationId);
    }

    /**
     * 清空当前用户当前知识库的会话聊天记录，并清理对应会话记忆
     *
     * @param datasetId 知识库ID
     * @return 删除记录数量
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int clearConversationRecords(Long datasetId) {
        String username = SecurityUtils.getUser().getUsername();
        List<AiChatRecordEntity> records = baseMapper.selectList(Wrappers.<AiChatRecordEntity>lambdaQuery()
                .eq(AiChatRecordEntity::getUsername, username)
                .eq(AiChatRecordEntity::getTenantId, TenantContextHolder.getTenantId())
                .eq(AiChatRecordEntity::getDatasetId, datasetId)
                .isNotNull(AiChatRecordEntity::getConversationId)
                .ne(AiChatRecordEntity::getConversationId, StrUtil.EMPTY));

        return removeConversationRecords(records);
    }

    /**
     * 删除聊天记录及其标注，并清理这些记录关联的会话记忆
     *
     * @param records 待删除聊天记录
     * @return 删除记录数量
     */
    private int removeConversationRecords(List<AiChatRecordEntity> records) {
        if (records.isEmpty()) {
            return 0;
        }
        Long[] recordIds = records.stream()
                .map(AiChatRecordEntity::getRecordId)
                .filter(Objects::nonNull)
                .toArray(Long[]::new);
        List<String> conversationIds = records.stream()
                .map(AiChatRecordEntity::getConversationId)
                .filter(StrUtil::isNotBlank)
                .distinct()
                .toList();

        if (ArrayUtil.isNotEmpty(recordIds)) {
            removeRecordAndStandardByIds(recordIds);
        }
        conversationIds.forEach(chatService::clearMemory);

		return recordIds.length;
	}

	// ==================== Dashboard统计分析实现 ====================

	/**
	 * 获取Dashboard核心指标概览
	 */
	@Override
	public DashboardOverviewVO getDashboardOverview(DateRangeDTO params) {
		Map<String, Object> queryParams = buildQueryParams(params);

		// 查询当前周期数据
		Map<String, Object> currentStats = baseMapper.selectOverviewStats(queryParams);

		// 计算上一周期日期范围
		LocalDate startDate = LocalDate.parse(params.getStartDate());
		LocalDate endDate = LocalDate.parse(params.getEndDate());
		long daysBetween = ChronoUnit.DAYS.between(startDate, endDate) + 1;

		LocalDate prevEndDate = startDate.minusDays(1);
		LocalDate prevStartDate = prevEndDate.minusDays(daysBetween - 1);

		Map<String, Object> prevQueryParams = new HashMap<>();
		prevQueryParams.put("prevStartDate", prevStartDate.toString());
		prevQueryParams.put("prevEndDate", prevEndDate.toString());

		// 查询上一周期数据
		Map<String, Object> prevStats = baseMapper.selectPreviousOverviewStats(prevQueryParams);

		// 构建响应对象
		DashboardOverviewVO overview = new DashboardOverviewVO();
		overview.setTotalChats(MapUtil.getLong(currentStats, "totalChats", 0L));
		overview.setTotalTokens(MapUtil.getLong(currentStats, "totalTokens", 0L));
		overview.setActiveUsers(MapUtil.getLong(currentStats, "activeUsers", 0L));
		overview.setAvgResponseTime(MapUtil.getLong(currentStats, "avgResponseTime", 0L));

		// 计算增长率
		DashboardOverviewVO.GrowthRate growthRate = new DashboardOverviewVO.GrowthRate();
		growthRate.setChats(calculateGrowthRate(MapUtil.getLong(prevStats, "totalChats", 0L),
				MapUtil.getLong(currentStats, "totalChats", 0L)));
		growthRate.setTokens(calculateGrowthRate(MapUtil.getLong(prevStats, "totalTokens", 0L),
				MapUtil.getLong(currentStats, "totalTokens", 0L)));
		growthRate.setUsers(calculateGrowthRate(MapUtil.getLong(prevStats, "activeUsers", 0L),
				MapUtil.getLong(currentStats, "activeUsers", 0L)));

		overview.setGrowthRate(growthRate);
		return overview;
	}

	/**
	 * 获取Token使用趋势
	 */
	@Override
	public TokenTrendVO getTokenTrend(DateRangeDTO params) {
		Map<String, Object> queryParams = buildQueryParams(params);
		List<Map<String, Object>> trendData = baseMapper.selectTokenTrend(queryParams);

		TokenTrendVO tokenTrend = new TokenTrendVO();
		tokenTrend.setDates(trendData.stream().map(m -> MapUtil.getStr(m, "date")).collect(Collectors.toList()));
		tokenTrend.setPromptTokens(
				trendData.stream().map(m -> MapUtil.getLong(m, "promptTokens", 0L)).collect(Collectors.toList()));
		tokenTrend.setCompletionTokens(
				trendData.stream().map(m -> MapUtil.getLong(m, "completionTokens", 0L)).collect(Collectors.toList()));
		tokenTrend.setTotalTokens(
				trendData.stream().map(m -> MapUtil.getLong(m, "totalTokens", 0L)).collect(Collectors.toList()));

		return tokenTrend;
	}

	/**
	 * 获取用户活跃度排行榜
	 */
	@Override
	public UserRankingVO getUserRanking(DateRangeDTO params, Integer limit, String orderBy) {
		Map<String, Object> queryParams = buildQueryParams(params);
		queryParams.put("limit", limit != null ? limit : 10);
		queryParams.put("orderBy", orderBy != null ? orderBy : "chats");

		List<UserRankingVO.UserRankingItem> users = baseMapper.selectUserRanking(queryParams);

		UserRankingVO userRanking = new UserRankingVO();
		userRanking.setUsers(users);
		return userRanking;
	}

	/**
	 * 获取AI模型使用分布统计
	 */
	@Override
	public ModelDistributionVO getModelDistribution(DateRangeDTO params) {
		Map<String, Object> queryParams = buildQueryParams(params);
		List<ModelDistributionVO.ModelDistributionItem> models = baseMapper.selectModelDistribution(queryParams);

		ModelDistributionVO modelDistribution = new ModelDistributionVO();
		modelDistribution.setModels(models);
		return modelDistribution;
	}

	/**
	 * 获取LLM调用状态分布统计
	 */
	@Override
	public LLMStatusVO getLLMStatus(DateRangeDTO params) {
		Map<String, Object> queryParams = buildQueryParams(params);
		List<LLMStatusVO.LLMStatusItem> statuses = baseMapper.selectLLMStatus(queryParams);

		// 计算成功率（状态码为'1'的占比）
		Double successRate = statuses.stream()
			.filter(s -> "1".equals(s.getStatus()))
			.findFirst()
			.map(LLMStatusVO.LLMStatusItem::getPercentage)
			.orElse(0.0);

		LLMStatusVO llmStatus = new LLMStatusVO();
		llmStatus.setStatuses(statuses);
		llmStatus.setSuccessRate(successRate);
		return llmStatus;
	}

	/**
	 * 获取知识库使用统计
	 */
	@Override
	public DatasetUsageVO getDatasetUsage(DateRangeDTO params) {
		Map<String, Object> queryParams = buildQueryParams(params);
		List<DatasetUsageVO.DatasetUsageItem> datasets = baseMapper.selectDatasetUsage(queryParams);

		DatasetUsageVO datasetUsage = new DatasetUsageVO();
		datasetUsage.setDatasets(datasets);
		return datasetUsage;
	}

	/**
	 * 获取时段活跃度热力图数据
	 */
	@Override
	public HeatmapVO getHeatmapData(DateRangeDTO params) {
		Map<String, Object> queryParams = buildQueryParams(params);
		List<HeatmapVO.HeatmapItem> data = baseMapper.selectHeatmapData(queryParams);

		HeatmapVO heatmap = new HeatmapVO();
		heatmap.setData(data);
		return heatmap;
	}

	/**
	 * 获取响应时间分布统计（箱线图）
	 */
	@Override
	public ResponseTimeVO getResponseTime(DateRangeDTO params) {
		Map<String, Object> queryParams = buildQueryParams(params);
		List<Map<String, Object>> rawData = baseMapper.selectResponseTimeStats(queryParams);

		// 按模型分组
		Map<String, List<Long>> modelTimesMap = rawData.stream()
			.collect(Collectors.groupingBy(m -> MapUtil.getStr(m, "model"),
					Collectors.mapping(m -> MapUtil.getLong(m, "use_time"), Collectors.toList())));

		// 计算每个模型的箱线图数据
		List<ResponseTimeVO.ModelResponseTime> models = modelTimesMap.entrySet().stream().map(entry -> {
			String model = entry.getKey();
			List<Long> times = entry.getValue();
			Collections.sort(times);

			ResponseTimeVO.ModelResponseTime modelStats = new ResponseTimeVO.ModelResponseTime();
			modelStats.setModel(model);

			if (!times.isEmpty()) {
				int size = times.size();
				modelStats.setMin(times.get(0));
				modelStats.setMax(times.get(size - 1));
				modelStats.setMedian(times.get(size / 2));
				modelStats.setQ1(times.get(size / 4));
				modelStats.setQ3(times.get(size * 3 / 4));

				// 计算异常值（IQR方法）
				long iqr = modelStats.getQ3() - modelStats.getQ1();
				long lowerBound = modelStats.getQ1() - (long) (1.5 * iqr);
				long upperBound = modelStats.getQ3() + (long) (1.5 * iqr);

				List<Long> outliers = times.stream()
					.filter(t -> t < lowerBound || t > upperBound)
					.collect(Collectors.toList());
				modelStats.setOutliers(outliers);
			}

			return modelStats;
		}).collect(Collectors.toList());

		ResponseTimeVO responseTime = new ResponseTimeVO();
		responseTime.setModels(models);
		return responseTime;
	}

	/**
	 * 获取Token配额类型分布趋势
	 */
	@Override
	public TokenTypeVO getTokenTypeDistribution(DateRangeDTO params) {
		Map<String, Object> queryParams = buildQueryParams(params);
		List<TokenTypeVO.TokenTypeItem> data = baseMapper.selectTokenTypeDistribution(queryParams);

		TokenTypeVO tokenType = new TokenTypeVO();
		tokenType.setData(data);
		return tokenType;
	}

	/**
	 * 获取网络搜索使用情况统计
	 */
	@Override
	public WebSearchUsageVO getWebSearchUsage(DateRangeDTO params) {
		Map<String, Object> queryParams = buildQueryParams(params);
		Map<String, Object> usageData = baseMapper.selectWebSearchUsage(queryParams);

		Long withSearch = MapUtil.getLong(usageData, "withSearch", 0L);
		Long total = MapUtil.getLong(usageData, "total", 0L);

		WebSearchUsageVO webSearch = new WebSearchUsageVO();
		webSearch.setWithSearch(withSearch);
		webSearch.setTotal(total);

		// 计算使用率
		if (total > 0) {
			double rate = (withSearch * 100.0) / total;
			webSearch.setUsageRate(Math.round(rate * 10.0) / 10.0);
		}
		else {
			webSearch.setUsageRate(0.0);
		}

		return webSearch;
	}

	// ==================== 私有辅助方法 ====================

	/**
	 * 构建查询参数Map
	 */
	private Map<String, Object> buildQueryParams(DateRangeDTO params) {
		Map<String, Object> map = new HashMap<>();
		map.put("startDate", params.getStartDate());
		map.put("endDate", params.getEndDate());
		map.put("tenantId", TenantContextHolder.getTenantId());
		if (StrUtil.isNotBlank(params.getInterval())) {
			map.put("interval", params.getInterval());
		}
		return map;
	}

	/**
	 * 计算增长率（百分比）
	 */
	private Double calculateGrowthRate(Long previous, Long current) {
		if (previous == null || previous == 0) {
			return current > 0 ? 100.0 : 0.0;
		}
		double rate = ((current - previous) * 100.0) / previous;
		return Math.round(rate * 10.0) / 10.0;
	}

}
