package com.shiwensoft.frame.aigc.support.handler.rag.strategy.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.sql.SqlInjectionUtils;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.aigc.constant.DocumentTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import com.shiwensoft.frame.aigc.service.AiChatRecordService;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.RagHelper;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.UnifiedRagStrategy;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceContext;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceStages;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 标准问答策略实现
 * <p>
 * 实现基于标准问答对的精确匹配功能，适用于FAQ、客服等需要精确回答的场景 只有当相似度超过阈值时，才返回对应的标准答案
 * </p>
 *
 * @author pig
 * @date 2024-03-14
 */
@Slf4j
@Component("standardQuestionAnswerStrategy")
@RequiredArgsConstructor
public class StandardQuestionAnswerStrategy implements UnifiedRagStrategy {

    private static final String HANDLER_TYPE = "Q2Q_STANDARD";

    private static final double HIGH_SIMILARITY_THRESHOLD = 0.9; // 高相似度阈值

    private static final String RECORD_ID_COLUMN = "record_id";

    private static final String QDRANT_ID_COLUMN = "qdrant_id";

    private final EmbeddingStoreService embeddingStoreService;

    @Lazy
    private final AiChatRecordService aiChatRecordService;

    @Override
    public boolean supports(String handlerType) {
        return HANDLER_TYPE.equals(handlerType);
    }

    /**
     * 执行不带溯源、且不追加文档权限过滤的标准问答检索。
     *
     * @param queryEmbedding 用户问题的向量表示
     * @param dataset 当前知识库配置
     * @param chatMessageDTO 用户问题和会话上下文
     * @return 命中时返回标准答案流，未命中时返回空流
     */
    @Override
    public Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
                                                ChatMessageDTO chatMessageDTO) {
        return processChat(queryEmbedding, dataset, chatMessageDTO, RagTraceContext.disabled(),
                DocumentVisibilityScope.unrestricted());
    }

    /**
     * 使用请求开始时固定的文档可见范围执行标准问答检索。
     *
     * @param queryEmbedding 用户问题的向量表示
     * @param dataset 当前知识库配置
     * @param chatMessageDTO 用户问题和会话上下文
     * @param visibilityScope 本次请求的文档可见范围快照，不能为空
     * @return 命中时返回标准答案流，未命中时返回空流
     * @throws NullPointerException 当文档可见范围为 {@code null} 时抛出
     */
    @Override
    public Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
                                                ChatMessageDTO chatMessageDTO,
                                                DocumentVisibilityScope visibilityScope) {
        return processChat(queryEmbedding, dataset, chatMessageDTO, RagTraceContext.disabled(), visibilityScope);
    }

    /**
     * 执行带实时溯源的标准问答检索。
     *
     * @param queryEmbedding 用户问题的向量表示
     * @param dataset        当前知识库配置
     * @param chatMessageDTO 用户问题和会话上下文
     * @param traceContext   当前请求的内存溯源上下文
     * @return 命中时返回标准答案流，未命中时返回空流以便调用方继续向量 RAG
     */
    @Override
    public Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
                                                ChatMessageDTO chatMessageDTO, RagTraceContext traceContext) {
        return processChat(queryEmbedding, dataset, chatMessageDTO, traceContext,
                DocumentVisibilityScope.unrestricted());
    }

    /**
     * 使用文档可见范围快照执行带实时溯源的标准问答检索。
     *
     * @param queryEmbedding 用户问题的向量表示
     * @param dataset 当前知识库配置
     * @param chatMessageDTO 用户问题和会话上下文
     * @param traceContext 当前请求的内存溯源上下文
     * @param visibilityScope 本次请求的文档可见范围快照，不能为空
     * @return 命中时返回标准答案流，未命中时返回空流
     * @throws NullPointerException 当文档可见范围为 {@code null} 时抛出
     */
    @Override
    public Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
                                                ChatMessageDTO chatMessageDTO, RagTraceContext traceContext,
                                                DocumentVisibilityScope visibilityScope) {
        Long tenantId = Objects.nonNull(chatMessageDTO.getTenantId())
                ? chatMessageDTO.getTenantId() : TenantContextHolder.getTenantId();
        return Flux.defer(() -> {
            log.debug("使用标准问答策略处理查询: {}", chatMessageDTO.getContent());
            double similarityThreshold = resolveSimilarityThreshold(dataset);
            traceContext.started(RagTraceStages.STANDARD_RETRIEVAL,
                    Map.of("topK", dataset.getTopK(), "minScore", similarityThreshold));

            List<EmbeddingMatch<TextSegment>> embeddingMatches;
            try {
                EmbeddingStore<TextSegment> embeddingStore = embeddingStoreService
                        .embeddingStore(dataset.getCollectionName());
                embeddingMatches = searchStandardQuestions(chatMessageDTO.getContent(), queryEmbedding, dataset,
                        similarityThreshold, embeddingStore, visibilityScope, tenantId);
                Map<String, Object> retrievalData = new LinkedHashMap<>();
                retrievalData.put("resultCount", embeddingMatches.size());
                retrievalData.put("candidates", RagTraceContext.candidates(embeddingMatches));
                traceContext.completed(RagTraceStages.STANDARD_RETRIEVAL, retrievalData);
            }
            catch (Exception exception) {
                traceContext.failed(RagTraceStages.STANDARD_RETRIEVAL, "STANDARD_RETRIEVAL_FAILED",
                        "标准问答检索失败");
                return Flux.error(exception);
            }

            if (RagHelper.isEmpty(embeddingMatches)) {
                log.debug("未找到相似度 > {} 的标准问题", similarityThreshold);
                return Flux.empty();
            }

            EmbeddingMatch<TextSegment> bestMatch = embeddingMatches.get(0);
            String candidateId = RagTraceContext.candidates(List.of(bestMatch)).get(0).getCandidateId();
            Map<String, Object> answerData = new LinkedHashMap<>();
            answerData.put("candidateId", candidateId);
            answerData.put("score", bestMatch.score());
            traceContext.started(RagTraceStages.STANDARD_ANSWER, answerData);

            String answer = bestMatch.embedded().metadata().getString(AiChatRecordEntity.Fields.answerText);
            String images = bestMatch.embedded().metadata().getString(AiSliceEntity.Fields.images);
            if (StrUtil.isBlankIfStr(answer)) {
                traceContext.completed(RagTraceStages.STANDARD_ANSWER,
                        Map.of("outcome", "EMPTY_STANDARD_ANSWER"));
                return Flux.just(new AiMessageResultDTO(dataset.getEmptyDesc()));
            }

            if (StrUtil.isNotBlank(images)) {
                for (String imgUrl : StrUtil.split(images, StrUtil.COMMA)) {
                    answer += StrUtil.format("\n<img src=\"/api{}\" />", imgUrl);
                }
            }

            log.debug("标准问答策略: 返回标准答案，相似度: {}", bestMatch.score());
            Map<String, Object> outcomeData = new LinkedHashMap<>();
            outcomeData.put("outcome", "ANSWERED");
            outcomeData.put("candidateId", candidateId);
            traceContext.completed(RagTraceStages.STANDARD_ANSWER, outcomeData);
            return Flux.just(new AiMessageResultDTO(answer));
        });

    }

    private double resolveSimilarityThreshold(AiDatasetEntity dataset) {
        if (Objects.isNull(dataset.getScore())) {
            return HIGH_SIMILARITY_THRESHOLD;
        }

        return NumberUtil.div(Double.parseDouble(dataset.getScore().toString()), 100.0, 2);
    }

    private List<EmbeddingMatch<TextSegment>> searchStandardQuestions(String queryText, Embedding queryEmbedding,
                                                                      AiDatasetEntity dataset,
                                                                      double similarityThreshold,
                                                                      EmbeddingStore<TextSegment> embeddingStore,
                                                                      DocumentVisibilityScope visibilityScope,
                                                                      Long tenantId) {
        if (visibilityScope.mode() == DocumentVisibilityScope.Mode.UNRESTRICTED) {
            EmbeddingSearchRequest searchRequest = RagHelper.buildSearchRequest(queryText, queryEmbedding, dataset,
                    DocumentTypeEnums.QUESTION.getType(), null, similarityThreshold, embeddingStore,
                    visibilityScope);
            return embeddingStore.search(searchRequest).matches();
        }

        List<EmbeddingMatch<TextSegment>> matches = new ArrayList<>();
        if (visibilityScope.mode() == DocumentVisibilityScope.Mode.RESTRICTED_IDS) {
            EmbeddingSearchRequest documentRequest = RagHelper.buildSearchRequest(queryText, queryEmbedding, dataset,
                    DocumentTypeEnums.QUESTION.getType(), null, similarityThreshold, embeddingStore,
                    visibilityScope);
            matches.addAll(embeddingStore.search(documentRequest).matches());
        }

        List<String> standardQuestionIds = listStandardQuestionIds(dataset.getId(), tenantId, RECORD_ID_COLUMN);
        if (CollUtil.isNotEmpty(standardQuestionIds)) {
            EmbeddingSearchRequest manualRequest = RagHelper.buildSearchRequestForAllowedIds(queryText,
                    queryEmbedding, dataset, DocumentTypeEnums.QUESTION.getType(), null, similarityThreshold,
                    embeddingStore, AiChatRecordEntity.Fields.recordId, standardQuestionIds);
            matches.addAll(embeddingStore.search(manualRequest).matches());
        }

        Map<String, EmbeddingMatch<TextSegment>> uniqueMatches = new LinkedHashMap<>();
        matches.forEach(match -> uniqueMatches.merge(match.embeddingId(), match,
                (left, right) -> left.score() >= right.score() ? left : right));
        return uniqueMatches.values()
                .stream()
                .sorted(Comparator.comparingDouble((EmbeddingMatch<TextSegment> match) -> match.score()).reversed())
                .limit(dataset.getTopK())
                .toList();
    }

    private List<String> listStandardQuestionIds(Long datasetId, Long tenantId, String idColumn) {
        if (SqlInjectionUtils.check(idColumn)) {
            throw new IllegalArgumentException("非法标准问答 ID 字段");
        }
        return aiChatRecordService.listObjs(Wrappers.<AiChatRecordEntity>query()
                        .select(idColumn)
                        .eq("tenant_id", tenantId)
                        .eq("dataset_id", datasetId)
                        .eq("standard_flag", YesNoEnum.YES.getCode())
                        .isNotNull(QDRANT_ID_COLUMN)
                        .ne(QDRANT_ID_COLUMN, StrUtil.EMPTY))
                .stream()
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .filter(StrUtil::isNotBlank)
                .toList();
    }

}
