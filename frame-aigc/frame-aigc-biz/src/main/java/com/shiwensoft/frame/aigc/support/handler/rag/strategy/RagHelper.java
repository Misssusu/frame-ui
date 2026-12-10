package com.shiwensoft.frame.aigc.support.handler.rag.strategy;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import com.shiwensoft.frame.aigc.constant.DocumentTypeEnums;
import com.shiwensoft.frame.aigc.constant.LLMUseStatusEnums;
import com.shiwensoft.frame.aigc.constant.SourceTypeEnums;
import com.shiwensoft.frame.aigc.constant.SummaryStatusEnums;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import com.shiwensoft.frame.aigc.service.AiChatRecordService;
import com.shiwensoft.frame.aigc.service.AiDocumentService;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.service.AiStreamAssistantService;
import com.shiwensoft.frame.aigc.support.handler.rag.SynonymQueryExpander;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceContext;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceStages;
import com.shiwensoft.frame.aigc.support.handler.websearch.WebSearchProvider;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.milvus.MilvusEmbeddingSearchMode;
import com.shiwensoft.frame.common.milvus.MilvusEmbeddingSearchRequest;
import com.shiwensoft.frame.common.milvus.MilvusEmbeddingStore;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.scoring.ScoringModel;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.aggregator.ContentAggregator;
import dev.langchain4j.rag.content.aggregator.DefaultContentAggregator;
import dev.langchain4j.rag.content.aggregator.ReRankingContentAggregator;
import dev.langchain4j.rag.query.Query;
import dev.langchain4j.service.TokenStream;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.comparison.IsIn;
import lombok.SneakyThrows;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.aigc.constant.AiPromptField.systemTime;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.*;
import static dev.langchain4j.store.embedding.filter.MetadataFilterBuilder.metadataKey;
import static java.util.Collections.singletonList;
import static java.util.Collections.singletonMap;

/**
 * 统一RAG辅助工具类
 * <p>
 * 合并了原RAG处理和切片向量化的功能，提供完整的RAG处理辅助方法： 1. 向量搜索：构建搜索请求、执行检索 2. 全文检索：BM25搜索支持 3.
 * 重排序：基于重排序模型的结果优化 4. 答案生成：AI模型结果总结 5. 数据转换：DTO转换、链接构建 6. 工具方法：空值判断、ID提取等
 * </p>
 *
 * @author pig
 * @date 2024-03-14
 */
@Slf4j
@UtilityClass
public class RagHelper {

    /**
     * 默认内容聚合器
     */
    public static final ContentAggregator DEFAULT_AGGREGATOR = new DefaultContentAggregator();

    /**
     * 构建向量搜索请求
     *
     * @param queryText 查询文本
     * @param queryEmbedding 查询向量
     * @param dataset        数据集配置
     * @param documentType   文档类型（可选，默认使用 ANSWER 类型）
     * @param topK           返回结果数量（可选，默认使用数据集配置）
     * @param minScore       最小分数（可选，默认使用数据集配置）
     * @param embeddingStore 向量存储
     * @return 搜索请求对象
     */
    public static EmbeddingSearchRequest buildSearchRequest(String queryText, Embedding queryEmbedding, AiDatasetEntity dataset,
                                                            String documentType, Integer topK, Double minScore, EmbeddingStore<TextSegment> embeddingStore) {
        return buildSearchRequest(queryText, queryEmbedding, dataset, documentType, topK, minScore, embeddingStore,
                DocumentVisibilityScope.unrestricted());
    }

    /**
     * 构建带文档可见范围的向量搜索请求。
     *
     * @param queryText 查询文本
     * @param queryEmbedding 查询向量
     * @param dataset 数据集配置
     * @param documentType 文档类型
     * @param topK 返回结果数量
     * @param minScore 最小分数
     * @param embeddingStore 向量存储
     * @param visibilityScope 本次请求的文档可见范围快照，不能为空
     * @return 搜索请求对象
     * @throws NullPointerException 当文档可见范围为 {@code null} 时抛出
     * @throws IllegalArgumentException 当可见范围为禁止召回时抛出
     */
    public static EmbeddingSearchRequest buildSearchRequest(String queryText, Embedding queryEmbedding,
                                                            AiDatasetEntity dataset, String documentType, Integer topK,
                                                            Double minScore, EmbeddingStore<TextSegment> embeddingStore,
                                                            DocumentVisibilityScope visibilityScope) {
        Filter visibilityFilter = null;
        if (visibilityScope.mode() == DocumentVisibilityScope.Mode.DENY_ALL) {
            throw new IllegalArgumentException("DENY_ALL 范围不得构造向量搜索请求");
        }
        if (visibilityScope.mode() == DocumentVisibilityScope.Mode.RESTRICTED_IDS) {
            Collection<String> documentIds = visibilityScope.documentIds().stream().map(String::valueOf).toList();
            visibilityFilter = new IsIn(AiSliceEntity.Fields.documentId, documentIds);
        }
        return buildSearchRequest(queryText, queryEmbedding, dataset, documentType, topK, minScore, embeddingStore,
                visibilityFilter);
    }

    /**
     * 构建限定指定字段 ID 的搜索请求，供无 {@code documentId} 的人工标注问答独立召回。
     * <p>
     * 向量库存储按元数据 {@code recordId} 过滤。
     *
     * @param queryText 查询文本
     * @param queryEmbedding 查询向量
     * @param dataset 数据集配置
     * @param documentType 文档类型
     * @param topK 返回结果数量
     * @param minScore 最小分数
     * @param embeddingStore 向量存储
     * @param filterKey 过滤字段，不能为空白
     * @param allowedIds 允许的 ID，不能为空集合
     * @return 搜索请求对象
     * @throws NullPointerException 当允许的 ID 集合或集合元素为 {@code null} 时抛出
     * @throws IllegalArgumentException 当过滤字段为空白或允许的 ID 集合为空时抛出
     */
    public static EmbeddingSearchRequest buildSearchRequestForAllowedIds(String queryText,
                                                                          Embedding queryEmbedding,
                                                                          AiDatasetEntity dataset,
                                                                          String documentType, Integer topK,
                                                                          Double minScore,
                                                                          EmbeddingStore<TextSegment> embeddingStore,
                                                                          String filterKey,
                                                                          Collection<String> allowedIds) {
        return buildSearchRequest(queryText, queryEmbedding, dataset, documentType, topK, minScore, embeddingStore,
                new IsIn(filterKey, List.copyOf(allowedIds)));
    }

    private static EmbeddingSearchRequest buildSearchRequest(String queryText, Embedding queryEmbedding,
                                                             AiDatasetEntity dataset, String documentType, Integer topK,
                                                             Double minScore, EmbeddingStore<TextSegment> embeddingStore,
                                                             Filter additionalFilter) {
        // 计算最终的最小分数：优先使用传入值，否则使用数据集配置
        double finalMinScore = Objects.nonNull(minScore) ? minScore
                : NumberUtil.div(Double.parseDouble(dataset.getScore().toString()), 100.0, 2);

        // 计算最终的返回数量：优先使用传入值，否则使用数据集配置
        int finalTopK = Objects.nonNull(topK) ? topK : dataset.getTopK();

        // 计算最终的文档类型：优先使用传入值，否则使用 ANSWER 类型
        String finalDocumentType = StrUtil.isNotBlank(documentType) ? documentType : DocumentTypeEnums.ANSWER.getType();

        Filter filter = metadataKey(AiDocumentEntity.Fields.datasetId).isEqualTo(dataset.getId().toString())
                .and(metadataKey(DocumentTypeEnums.Fields.type).isEqualTo(finalDocumentType));
        if (additionalFilter != null) {
            filter = filter.and(additionalFilter);
        }

        if (embeddingStore instanceof MilvusEmbeddingStore) {
            return MilvusEmbeddingSearchRequest.milvusBuilder()
                    .queryEmbedding(queryEmbedding)
                    .sparseQueryText(queryText)
                    .searchMode(MilvusEmbeddingSearchMode.HYBRID) // hybrid search
                    .filter(filter)
                    .minScore(finalMinScore)
                    .maxResults(finalTopK)
                    .build();
        }

        return EmbeddingSearchRequest.builder()
                .queryEmbedding(queryEmbedding)
                .maxResults(finalTopK)
                .query(queryText)
                .filter(filter)
                .minScore(finalMinScore)
                .build();
    }

    /**
     * 同义变体补召回并加权合并
     * <p>
     * 对每个同义变体查询执行 embed + 向量检索（minScore 由向量库按原始分数过滤），
     * 变体结果分数乘以其权重后与原查询结果按 embeddingId 去重合并（保留最高分），
     * 降序截断 topK。任一变体失败仅跳过该变体，不影响整体结果。
     *
     * @param primaryMatches  原查询的检索结果（权重 1.0，不缩放）
     * @param expandedQueries 扩展查询列表，首项为原查询（已检索过，跳过），其后为变体
     * @param embeddingModel  数据集对应的向量模型
     * @param dataset         数据集配置
     * @param documentType    文档类型过滤（可为 null，默认 ANSWER）
     * @param topK            返回数量（可为 null，默认取数据集配置）
     * @param embeddingStore  向量存储实例
     * @return 合并后的检索结果
     */
    public static List<EmbeddingMatch<TextSegment>> mergeSynonymRecall(List<EmbeddingMatch<TextSegment>> primaryMatches,
                                                                       List<SynonymQueryExpander.ExpandedQuery> expandedQueries, DimensionAwareEmbeddingModel embeddingModel,
                                                                       AiDatasetEntity dataset, String documentType, Integer topK, EmbeddingStore<TextSegment> embeddingStore) {
        return mergeSynonymRecall(primaryMatches, expandedQueries, embeddingModel, dataset, documentType, topK,
                embeddingStore, DocumentVisibilityScope.unrestricted(), RagHelper::ignoreDegradation);
    }

    /**
     * 使用同一文档范围快照执行同义变体补召回。
     *
     * @param primaryMatches 原查询的检索结果
     * @param expandedQueries 扩展查询列表，首项为已完成检索的原查询
     * @param embeddingModel 数据集对应的向量模型
     * @param dataset 数据集配置
     * @param documentType 文档类型过滤；可为 {@code null}
     * @param topK 返回数量；可为 {@code null}，此时使用数据集配置
     * @param embeddingStore 向量存储实例
     * @param visibilityScope 本次请求的文档可见范围快照，不能为空
     * @return 合并、去重并按分数降序截断后的检索结果
     * @throws NullPointerException 当文档可见范围为 {@code null} 时抛出
     */
    public static List<EmbeddingMatch<TextSegment>> mergeSynonymRecall(List<EmbeddingMatch<TextSegment>> primaryMatches,
                                                                       List<SynonymQueryExpander.ExpandedQuery> expandedQueries,
                                                                       DimensionAwareEmbeddingModel embeddingModel,
                                                                       AiDatasetEntity dataset, String documentType,
                                                                       Integer topK, EmbeddingStore<TextSegment> embeddingStore,
                                                                       DocumentVisibilityScope visibilityScope) {
        return mergeSynonymRecall(primaryMatches, expandedQueries, embeddingModel, dataset, documentType, topK,
                embeddingStore, visibilityScope, RagHelper::ignoreDegradation);
    }

    /**
     * 同义变体补召回并报告不阻断主检索的降级信息。
     * <p>
     * 批量向量化失败时保留原查询结果；单个变体检索失败时只跳过该变体。
     * 两类失败均通过回调输出稳定错误码和脱敏文案。
     * </p>
     *
     * @param primaryMatches      原查询的检索结果
     * @param expandedQueries     扩展查询列表，首项为已完成检索的原查询
     * @param embeddingModel      数据集对应的向量模型
     * @param dataset             数据集配置
     * @param documentType        文档类型过滤；可为 {@code null}
     * @param topK                返回数量；可为 {@code null}，此时使用数据集配置
     * @param embeddingStore      向量存储实例
     * @param degradationConsumer 降级回调，依次接收错误码和脱敏文案，不可为 {@code null}
     * @return 合并、去重并按分数降序截断后的检索结果；降级时至少保留原查询结果
     */
    public static List<EmbeddingMatch<TextSegment>> mergeSynonymRecall(
            List<EmbeddingMatch<TextSegment>> primaryMatches,
            List<SynonymQueryExpander.ExpandedQuery> expandedQueries,
            DimensionAwareEmbeddingModel embeddingModel,
            AiDatasetEntity dataset,
            String documentType,
            Integer topK,
            EmbeddingStore<TextSegment> embeddingStore,
            BiConsumer<String, String> degradationConsumer) {
        return mergeSynonymRecall(primaryMatches, expandedQueries, embeddingModel, dataset, documentType, topK,
                embeddingStore, DocumentVisibilityScope.unrestricted(), degradationConsumer);
    }

    /**
     * 使用同一文档范围快照执行同义变体补召回并报告降级信息。
     * <p>
     * 禁止召回时直接返回空列表；补召回失败时保留原查询结果并通知降级回调。
     * </p>
     *
     * @param primaryMatches 原查询的检索结果
     * @param expandedQueries 扩展查询列表，首项为已完成检索的原查询
     * @param embeddingModel 数据集对应的向量模型
     * @param dataset 数据集配置
     * @param documentType 文档类型过滤；可为 {@code null}
     * @param topK 返回数量；可为 {@code null}，此时使用数据集配置
     * @param embeddingStore 向量存储实例
     * @param visibilityScope 本次请求的文档可见范围快照，不能为空
     * @param degradationConsumer 降级回调，依次接收错误码和脱敏文案；可为 {@code null}，此时忽略降级通知
     * @return 合并、去重并按分数降序截断后的检索结果
     * @throws NullPointerException 当文档可见范围为 {@code null} 时抛出
     */
    public static List<EmbeddingMatch<TextSegment>> mergeSynonymRecall(
            List<EmbeddingMatch<TextSegment>> primaryMatches,
            List<SynonymQueryExpander.ExpandedQuery> expandedQueries,
            DimensionAwareEmbeddingModel embeddingModel,
            AiDatasetEntity dataset,
            String documentType,
            Integer topK,
            EmbeddingStore<TextSegment> embeddingStore,
            DocumentVisibilityScope visibilityScope,
            BiConsumer<String, String> degradationConsumer) {
        if (visibilityScope.mode() == DocumentVisibilityScope.Mode.DENY_ALL) {
            return List.of();
        }

        // 无同义变体：原样返回，链路行为与未接入前完全一致
        if (expandedQueries.size() <= 1) {
            return primaryMatches;
        }

        Map<String, EmbeddingMatch<TextSegment>> merged = new LinkedHashMap<>();
        primaryMatches.forEach(match -> merged.merge(match.embeddingId(), match, RagHelper::higherScore));

        List<SynonymQueryExpander.ExpandedQuery> variants = expandedQueries.subList(1, expandedQueries.size());
        try {
            // 全部变体一次批量向量化，避免逐个 embed 的多次远程 API 往返
            List<TextSegment> segments = variants.stream().map(variant -> TextSegment.from(variant.text())).toList();
            List<Embedding> embeddings = embeddingModel.embedAll(segments).content();

            for (int i = 0; i < variants.size(); i++) {
                SynonymQueryExpander.ExpandedQuery variant = variants.get(i);
                try {
                    EmbeddingSearchRequest request = buildSearchRequest(variant.text(), embeddings.get(i), dataset,
                            documentType, topK, null, embeddingStore, visibilityScope);
                    for (EmbeddingMatch<TextSegment> match : embeddingStore.search(request).matches()) {
                        // EmbeddingMatch 不可变，缩放分数需重建实例
                        EmbeddingMatch<TextSegment> weighted = new EmbeddingMatch<>(match.score() * variant.weight(),
                                match.embeddingId(), match.embedding(), match.embedded());
                        merged.merge(weighted.embeddingId(), weighted, RagHelper::higherScore);
                    }
                } catch (Exception e) {
                    log.warn("同义变体检索失败，跳过该变体: {} - {}", variant.text(), e.getMessage(), e);
                    notifyDegradation(degradationConsumer,
                            "SYNONYM_VARIANT_RETRIEVAL_FAILED",
                            "部分同义词变体检索失败，已跳过失败变体");
                }
            }
        } catch (Exception e) {
            // 批量向量化失败：放弃全部变体补召回，原查询结果不受影响
            log.warn("同义变体向量化失败，跳过补召回: {}", e.getMessage(), e);
            notifyDegradation(degradationConsumer,
                    "SYNONYM_EMBEDDING_FAILED",
                    "同义词变体向量化失败，已仅保留原问题检索结果");
        }

        int finalTopK = Objects.nonNull(topK) ? topK : dataset.getTopK();
        return merged.values()
                .stream()
                .sorted(Comparator.comparingDouble((EmbeddingMatch<TextSegment> match) -> match.score()).reversed())
                .limit(finalTopK)
                .collect(Collectors.toList());
    }

    /**
     * 取分数较高者，用于按 embeddingId 去重合并
     */
    private static EmbeddingMatch<TextSegment> higherScore(EmbeddingMatch<TextSegment> a,
                                                           EmbeddingMatch<TextSegment> b) {
        return a.score() >= b.score() ? a : b;
    }

    /**
     * 对搜索结果进行重排序
     *
     * @param dataset          数据集配置
     * @param queryContent     查询内容
     * @param embeddingMatches 匹配结果
     * @return 重排序后的内容列表
     */
    public static List<Content> rerankSearchResults(AiDatasetEntity dataset, String queryContent,
                                                    List<EmbeddingMatch<TextSegment>> embeddingMatches) {
        return rerankSearchResults(dataset, queryContent, embeddingMatches, RagHelper::ignoreDegradation);
    }

    /**
     * 对搜索结果进行重排序，并报告回退到默认排序的降级信息。
     *
     * @param dataset             数据集配置
     * @param queryContent        用户查询内容
     * @param embeddingMatches    召回结果
     * @param degradationConsumer 降级回调，依次接收错误码和脱敏文案，不可为 {@code null}
     * @return 配置有效时返回模型重排结果；模型不可用或执行失败时返回默认聚合结果
     */
    public static List<Content> rerankSearchResults(AiDatasetEntity dataset, String queryContent,
                                                    List<EmbeddingMatch<TextSegment>> embeddingMatches,
                                                    BiConsumer<String, String> degradationConsumer) {
        // 如果没有配置重排序模型，使用默认聚合器
        if (StrUtil.isBlank(dataset.getRerankerModel())) {
            return defaultRerank(queryContent, embeddingMatches);
        }

        try {
            ModelProvider modelProvider = SpringUtil.getBean(ModelProvider.class);
            return rerankSearchResults(dataset, queryContent, embeddingMatches, modelProvider, degradationConsumer);
        }
        catch (Exception e) {
            log.warn("重排序失败: {}", e.getMessage(), e);
            notifyDegradation(degradationConsumer,
                    "RERANK_FAILED",
                    "重排执行失败，已使用默认排序");
            return defaultRerank(queryContent, embeddingMatches);
        }
    }

    /**
     * 使用指定模型提供者对搜索结果进行重排序，并报告默认排序回退。
     * <p>
     * 该重载供已完成依赖注入的 RAG 策略使用，避免再次通过全局 Spring 上下文查找模型提供者。
     * </p>
     *
     * @param dataset             数据集配置
     * @param queryContent        用户查询内容
     * @param embeddingMatches    召回结果
     * @param modelProvider       当前策略已注入的模型提供者
     * @param degradationConsumer 降级回调，依次接收错误码和脱敏文案，不可为 {@code null}
     * @return 模型重排结果；模型不可用或执行失败时返回默认聚合结果
     */
    public static List<Content> rerankSearchResults(AiDatasetEntity dataset, String queryContent,
                                                    List<EmbeddingMatch<TextSegment>> embeddingMatches,
                                                    ModelProvider modelProvider,
                                                    BiConsumer<String, String> degradationConsumer) {
        if (StrUtil.isBlank(dataset.getRerankerModel())) {
            return defaultRerank(queryContent, embeddingMatches);
        }

        try {
            ScoringModel rerankerModel = modelProvider.getRerankerModel(dataset.getRerankerModel());

            if (Objects.nonNull(rerankerModel)) {
                Query query = Query.from(queryContent);
                Map<Query, Collection<List<Content>>> queryToContents = singletonMap(query,
                        singletonList(embeddingMatches.stream()
                                .map(match -> Content.from(match.embedded()))
                                .toList()));
                ContentAggregator contentAggregator = ReRankingContentAggregator.builder()
                        .scoringModel(rerankerModel)
                        .build();
                return contentAggregator.aggregate(queryToContents);
            }
            notifyDegradation(degradationConsumer,
                    "RERANK_MODEL_UNAVAILABLE",
                    "重排模型不可用，已使用默认排序");
        } catch (Exception e) {
            log.warn("重排序失败: {}", e.getMessage(), e);
            notifyDegradation(degradationConsumer,
                    "RERANK_FAILED",
                    "重排执行失败，已使用默认排序");
        }

        return defaultRerank(queryContent, embeddingMatches);
    }

    /**
     * 处理空搜索结果
     * <p>
     * 根据数据集配置决定未命中知识库时的回答方式：
     * <ul>
     *     <li>webSearchFlag=0：直接返回预设空提示 emptyDesc</li>
     *     <li>webSearchFlag=1：先联网搜索，再由大模型增强回答</li>
     * </ul>
     * 支持推理模型的思考过程输出，联网搜索或大模型异常时兜底返回 emptyDesc。
     *
     * @param dataset        数据集配置
     * @param chatMessageDTO 聊天消息
     * @param recordId       聊天记录ID（可选）
     * @return 空结果响应，包含思考过程和回答内容
     */
    public static Flux<AiMessageResultDTO> handleEmptyResult(AiDatasetEntity dataset, ChatMessageDTO chatMessageDTO,
                                                             Long recordId) {
        return handleEmptyResult(dataset, chatMessageDTO, recordId, RagTraceContext.disabled());
    }

    /**
     * 处理空搜索结果，并将联网兜底阶段写入当前临时溯源流。
     *
     * @param dataset        数据集配置
     * @param chatMessageDTO 聊天消息
     * @param recordId       聊天记录 ID；可为 {@code null}
     * @param traceContext   当前请求的内存溯源上下文；禁用时传 {@link RagTraceContext#disabled()}
     * @return 空结果响应流；联网增强失败时回退为数据集预设空提示
     */
    public static Flux<AiMessageResultDTO> handleEmptyResult(AiDatasetEntity dataset, ChatMessageDTO chatMessageDTO,
                                                             Long recordId, RagTraceContext traceContext) {
        // 更新聊天记录状态为"没有查询到向量"
        if (Objects.nonNull(recordId)) {
            AiChatRecordService chatRecordService = SpringUtil.getBean(AiChatRecordService.class);
            AiChatRecordEntity record = new AiChatRecordEntity();
            record.setRecordId(recordId);
            record.setLlmFlag(LLMUseStatusEnums.NO_VECTOR.getStatus());
            chatRecordService.updateById(record);
        }

        // 知识库级联网搜索开关：未开启时直接返回预设的空结果描述
        if (!YesNoEnum.YES.getCode().equals(dataset.getWebSearchFlag())) {
            return Flux.just(new AiMessageResultDTO(dataset.getEmptyDesc()));
        }

        // 使用联网搜索增强后由大模型生成回答（支持思考过程）
        traceContext.started(RagTraceStages.WEB_SEARCH_FALLBACK);
        try {
            ModelProvider modelProvider = SpringUtil.getBean(ModelProvider.class);
            AiStreamAssistantService streamAssistantService = modelProvider
                    .getAiStreamAssistant(chatMessageDTO.getModelName())
                    .getValue();

            WebSearchProvider webSearchProvider = SpringUtil.getBean(WebSearchProvider.class);
            String searchResult = webSearchProvider.search(chatMessageDTO.getContent());
            traceContext.completed(RagTraceStages.WEB_SEARCH_FALLBACK,
                    Map.of("resultLength", StrUtil.length(searchResult)));
            String userContent = PromptBuilder.render(WEB_SEARCH, Map.of("input", chatMessageDTO.getContent(),
                    "currentDate", DateUtil.now(), "searchResult", searchResult));
            Map<String, Object> generationData = new LinkedHashMap<>();
            generationData.put("model", chatMessageDTO.getModelName());
            generationData.put("promptCodes", List.of(WEB_SEARCH));
            generationData.put("inputSource", "WEB_SEARCH");
            traceContext.started(RagTraceStages.LLM_GENERATION, generationData);

            TokenStream tokenStream = streamAssistantService.chatTokenStream(
                    chatMessageDTO.getConversationId(),
                    userContent
            );

            return Flux.create(emitter -> {
                emitter.onDispose(() -> log.debug("Empty result LLM stream cancelled for conversation: {}", chatMessageDTO.getConversationId()));

                tokenStream
                        .onPartialResponse(partialResponse -> {
                            AiMessageResultDTO result = new AiMessageResultDTO();
                            result.setMessage(partialResponse);
                            result.setExtLinks(List.of(new AiMessageResultDTO.ExtLink("未匹配知识库内容，由联网搜索增强后返回", null, null)));
                            emitter.next(result);
                        })
                        .onPartialThinking(partialThinking -> {
                            AiMessageResultDTO result = new AiMessageResultDTO();
                            result.setReasoningContent(partialThinking.text());
                            emitter.next(result);
                        })
                        .onCompleteResponse(completeResponse -> {
                            traceContext.completed(RagTraceStages.LLM_GENERATION,
                                    Map.of("outcome", "WEB_SEARCH_ANSWERED"));
                            AiMessageResultDTO finalMessage = new AiMessageResultDTO();
                            finalMessage.setFinish(true);
                            emitter.next(finalMessage);
                            emitter.complete();
                        })
                        .onError(error -> {
                            traceContext.failed(RagTraceStages.LLM_GENERATION,
                                    "WEB_SEARCH_LLM_FAILED", "联网增强生成失败");
                            log.error("Error in empty result LLM for conversation {}: {}",
                                    chatMessageDTO.getConversationId(), error.getMessage(), error);
                            emitter.error(error);
                        })
                        .start();
            });
        } catch (Exception e) {
            traceContext.failed(RagTraceStages.WEB_SEARCH_FALLBACK,
                    "WEB_SEARCH_FAILED", "联网搜索失败");
            log.error("大模型回答生成失败: {}", e.getMessage(), e);
            return Flux.just(new AiMessageResultDTO(dataset.getEmptyDesc()));
        }
    }

    /**
     * 构建参考资料链接
     *
     * @param embeddingMatches 匹配结果
     * @param documentService  文档服务
     * @return 参考链接列表
     */
    @SneakyThrows
    public static List<AiMessageResultDTO.ExtLink> buildReferenceLinks(
            List<EmbeddingMatch<TextSegment>> embeddingMatches, AiDocumentService documentService) {
        List<AiMessageResultDTO.ExtLink> extLinks = new ArrayList<>();

        for (EmbeddingMatch<TextSegment> match : embeddingMatches) {
            String documentId = match.embedded().metadata().getString(AiSliceEntity.Fields.documentId);
            if (Objects.isNull(documentId)) {
                continue;
            }

            Float distance = match.score().floatValue();
            AiDocumentEntity document = documentService.getById(Long.parseLong(documentId));
            if (Objects.nonNull(document)) {
                extLinks.add(new AiMessageResultDTO.ExtLink(document.getName(),
                        String.format("/admin/sys-file/oss/file?fileName=%s", document.getFileUrl()), distance));
            }
        }

        return extLinks.stream().distinct().toList();
    }


    /**
     * 合并多个搜索结果（支持可变参数）
     *
     * @param searchResults 多个搜索结果列表
     * @return 合并后的结果
     */
    @SafeVarargs
    public static List<EmbeddingMatch<TextSegment>> mergeSearchResults(
            List<EmbeddingMatch<TextSegment>>... searchResults) {
        List<EmbeddingMatch<TextSegment>> mergedResults = new ArrayList<>();

        for (List<EmbeddingMatch<TextSegment>> results : searchResults) {
            if (CollUtil.isNotEmpty(results)) {
                mergedResults.addAll(results);
            }
        }

        return mergedResults;
    }

    /**
     * 验证搜索结果是否为空
     *
     * @param embeddingMatches 搜索结果
     * @return true表示为空，false表示有结果
     */
    public static boolean isEmpty(List<EmbeddingMatch<TextSegment>> embeddingMatches) {
        return CollUtil.isEmpty(embeddingMatches);
    }

    /**
     * 提取嵌入ID列表（用于统计命中次数）
     *
     * @param embeddingMatches 匹配结果
     * @return 嵌入ID列表
     */
    public static List<String> extractEmbeddingIds(List<EmbeddingMatch<TextSegment>> embeddingMatches) {
        return embeddingMatches.stream().map(EmbeddingMatch::embeddingId).filter(Objects::nonNull).toList();
    }

    private static void notifyDegradation(BiConsumer<String, String> degradationConsumer,
                                          String code, String safeMessage) {
        try {
            degradationConsumer.accept(code, safeMessage);
        }
        catch (RuntimeException exception) {
            log.debug("报告 RAG 降级信息失败，已忽略: {}", exception.getMessage(), exception);
        }
    }

    private static void ignoreDegradation(String code, String safeMessage) {
        // 未开启执行溯源时保持原有降级行为，不额外处理。
    }

    private static List<Content> defaultRerank(String queryContent,
                                               List<EmbeddingMatch<TextSegment>> embeddingMatches) {
        Query query = Query.from(queryContent);
        Map<Query, Collection<List<Content>>> queryToContents = singletonMap(query,
                singletonList(embeddingMatches.stream().map(match -> Content.from(match.embedded())).toList()));
        return DEFAULT_AGGREGATOR.aggregate(queryToContents);
    }

    /**
     * 结果总结输出 使用AI模型对检索到的多个结果进行总结，生成最终回答
     * 支持推理模型的思考过程输出
     *
     * @param dataset        数据集配置信息
     * @param chatMessageDTO 聊天消息DTO，包含用户问题和对话上下文
     * @param resultList     从向量库检索到的相关文本片段列表
     * @return 返回AI生成的总结回答流，包含思考过程和回答内容
     */
    public static Flux<AiMessageResultDTO> summaryResult(AiDatasetEntity dataset, ChatMessageDTO chatMessageDTO,
                                                         List<String> resultList) {
        ModelProvider modelProvider = SpringUtil.getBean(ModelProvider.class);
        AiStreamAssistantService streamAssistantService = modelProvider
                .getAiStreamAssistant(chatMessageDTO.getModelName())
                .getValue();

        String systemPrompt = PromptBuilder.render(KNOWLEDGE_SYSTEM);
        String userContent = PromptBuilder.render(KNOWLEDGE_USER,
                Map.of("contents", CollUtil.join(resultList, StrUtil.CRLF), "userMessage",
                        chatMessageDTO.getContent(), "emptyDesc", dataset.getEmptyDesc(), systemTime,
                        DateUtil.now()));

        if (SpringUtil.getBean(AiModelService.class).isReferencePreservingParserEnabled()) {
            userContent += "\n- 已知信息中的任何图片、链接都应直接原样返回在回答中。";
        }

        TokenStream tokenStream = streamAssistantService.chatTokenStream(
                chatMessageDTO.getConversationId(),
                systemPrompt,
                userContent
        );

        return Flux.create(emitter -> {
            emitter.onDispose(() -> log.debug("RAG summary stream cancelled for conversation: {}", chatMessageDTO.getConversationId()));

            tokenStream
                    .onPartialResponse(partialResponse -> {
                        AiMessageResultDTO result = new AiMessageResultDTO();
                        result.setMessage(partialResponse);
                        emitter.next(result);
                    })
                    .onPartialThinking(partialThinking -> {
                        AiMessageResultDTO result = new AiMessageResultDTO();
                        result.setReasoningContent(partialThinking.text());
                        emitter.next(result);
                    })
                    .onCompleteResponse(completeResponse -> {
                        AiMessageResultDTO finalMessage = new AiMessageResultDTO();
                        finalMessage.setFinish(true);
                        emitter.next(finalMessage);
                        emitter.complete();
                    })
                    .onError(error -> {
                        log.error("Error in RAG summary for conversation {}: {}",
                                chatMessageDTO.getConversationId(), error.getMessage(), error);
                        emitter.error(error);
                    })
                    .start();
        });
    }

    // ========== 以下为切片向量化相关方法 ==========

    /**
     * 判断是否应跳过摘要处理
     *
     * @param aiDataset      知识库配置
     * @param documentEntity 文档实体
     * @return true表示应跳过，false表示继续处理
     */
    public static boolean shouldSkipSummary(AiDatasetEntity aiDataset, AiDocumentEntity documentEntity) {
        return YesNoEnum.YES.getCode().equals(aiDataset.getPreSummary())
                && !SourceTypeEnums.QA.getType().equals(documentEntity.getSourceType())
                && !SummaryStatusEnums.SUMMARYED.getStatus().equals(documentEntity.getSummaryStatus());
    }


    /**
     * 执行重排序（简化版，支持查询内容）
     *
     * @param embeddingMatches 原始检索结果
     * @param queryContent     查询内容
     * @return 重排序后的结果
     */
    public static List<EmbeddingMatch<TextSegment>> performReranking(List<EmbeddingMatch<TextSegment>> embeddingMatches,
                                                                     String queryContent) {
        if (embeddingMatches.isEmpty()) {
            return embeddingMatches;
        }

        try {
            // 使用默认聚合器进行重排序
            Query query = Query.from(queryContent);
            Map<Query, Collection<List<Content>>> queryToContents = singletonMap(query, singletonList(
                    embeddingMatches.stream().map(match -> Content.from(match.embedded())).toList()));

            return DEFAULT_AGGREGATOR.aggregate(queryToContents)
                    .stream()
                    .map(content -> embeddingMatches.stream()
                            .filter(match -> content.textSegment().text().equals(match.embedded().text()))
                            .findFirst()
                            .orElse(null))
                    .filter(Objects::nonNull)
                    .toList();
        } catch (Exception e) {
            log.warn("重排序失败: {}", e.getMessage(), e);
            return embeddingMatches;
        }
    }

}
