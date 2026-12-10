package com.shiwensoft.frame.aigc.support.handler.rag.strategy.impl;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.config.AsyncEmbeddingConfiguration;
import com.shiwensoft.frame.aigc.constant.DocumentTypeEnums;
import com.shiwensoft.frame.aigc.constant.KnowledgeModeEnums;
import com.shiwensoft.frame.aigc.constant.SliceStatusEnums;
import com.shiwensoft.frame.aigc.constant.SourceTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.mapper.AiSliceMapper;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.EmbeddingStrategy;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 默认向量化策略实现
 * <p>
 * 适用于 Milvus、Qdrant、Chroma 等标准向量数据库 采用逐个切片向量化的方式，支持摘要增强和灵活的元数据配置
 * </p>
 *
 * @author pig
 * @date 2024-03-14
 */
@Slf4j
@Component
public class DefaultEmbeddingStrategy implements EmbeddingStrategy {

    private final ModelProvider modelProvider;

    private final EmbeddingStoreService embeddingStoreService;

    private final AsyncEmbeddingConfiguration asyncConfig;

    private final Executor embeddingExecutor;

    private final AiSliceMapper sliceMapper;

    public DefaultEmbeddingStrategy(ModelProvider modelProvider, EmbeddingStoreService embeddingStoreService,
                                    AsyncEmbeddingConfiguration asyncConfig, @Qualifier("embeddingExecutor") Executor embeddingExecutor,
                                    AiSliceMapper sliceMapper) {
        this.modelProvider = modelProvider;
        this.embeddingStoreService = embeddingStoreService;
        this.asyncConfig = asyncConfig;
        this.embeddingExecutor = embeddingExecutor;
        this.sliceMapper = sliceMapper;
    }

    @Override
    public boolean supports(EmbeddingStore<TextSegment> embeddingStore) {
        // 默认策略支持所有非 Neo4j 的向量存储
        return !embeddingStore.getClass().getSimpleName().contains("Neo4j");
    }

    @Override
    public void processEmbedding(AiDocumentEntity documentEntity, AiDatasetEntity aiDataset,
                                 List<AiSliceEntity> sliceEntityList, EmbeddingStore<TextSegment> embeddingStore) {

        log.info("使用默认策略处理文档向量化: {}, 切片数量: {}", documentEntity.getName(), sliceEntityList.size());

        // 获取向量化模型
        DimensionAwareEmbeddingModel embeddingModel = modelProvider.getEmbeddingModel(aiDataset.getEmbeddingModel());

        // 检查是否启用异步处理
        if (asyncConfig.isEnabled() && sliceEntityList.size() > 1) {
            processEmbeddingAsync(documentEntity, aiDataset, sliceEntityList, embeddingModel, embeddingStore);
        } else {
            processEmbeddingSync(documentEntity, aiDataset, sliceEntityList, embeddingModel, embeddingStore);
        }
    }

    /**
     * 同步处理向量化(原有逻辑)
     */
    private void processEmbeddingSync(AiDocumentEntity documentEntity, AiDatasetEntity aiDataset,
                                      List<AiSliceEntity> sliceEntityList, DimensionAwareEmbeddingModel embeddingModel,
                                      EmbeddingStore<TextSegment> embeddingStore) {

        log.debug("使用同步模式处理文档向量化: {}", documentEntity.getName());

        int processedCount = 0;
        int failedCount = 0;

        // 逐个处理每个切片
        for (AiSliceEntity slice : sliceEntityList) {
            try {
                if (processSlice(slice, documentEntity, aiDataset, embeddingModel, embeddingStore)) {
                    processedCount++;
                } else {
                    failedCount++;
                }
            } catch (Exception e) {
                log.warn("切片 {} 向量化失败: {}", slice.getName(), e.getMessage(), e);
                slice.setSliceStatus(SliceStatusEnums.FAILED.getStatus());
                failedCount++;
            }

            sliceMapper.updateById(slice);
        }

        log.debug("同步模式: 成功处理 {} 个切片，失败 {} 个", processedCount, failedCount);
    }

    /**
     * 异步并发处理向量化
     */
    private void processEmbeddingAsync(AiDocumentEntity documentEntity, AiDatasetEntity aiDataset,
                                       List<AiSliceEntity> sliceEntityList, DimensionAwareEmbeddingModel embeddingModel,
                                       EmbeddingStore<TextSegment> embeddingStore) {

        log.debug("使用异步模式处理文档向量化: {}, 批次大小: {}", documentEntity.getName(), asyncConfig.getBatchSize());

        long startTime = System.currentTimeMillis();

        // 使用原子计数器保证线程安全
        AtomicInteger processedCount = new AtomicInteger(0);
        AtomicInteger failedCount = new AtomicInteger(0);

        // 收集处理完成的切片，批量更新以避免锁等待超时
        List<AiSliceEntity> processedSlices = java.util.Collections.synchronizedList(new ArrayList<>());

        // 将切片列表分批处理
        List<List<AiSliceEntity>> batches = partitionList(sliceEntityList, asyncConfig.getBatchSize());
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        // 获取当前租户ID，用于异步任务中保持租户上下文
        Long tenantId = TenantContextHolder.getTenantId();

        // 为每批切片创建异步任务
        for (List<AiSliceEntity> batch : batches) {
            for (AiSliceEntity slice : batch) {
                CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
                    TenantBroker.runAs(tenantId, t -> {
                        try {
                            if (processSlice(slice, documentEntity, aiDataset, embeddingModel, embeddingStore)) {
                                processedCount.incrementAndGet();
                            } else {
                                failedCount.incrementAndGet();
                            }
                        } catch (Exception e) {
                            log.warn("切片 {} 向量化失败: {}", slice.getName(), e.getMessage(), e);
                            slice.setSliceStatus(SliceStatusEnums.FAILED.getStatus());
                            failedCount.incrementAndGet();
                        }
                        // 收集处理完成的切片，稍后批量更新
                        processedSlices.add(slice);
                    });
                }, embeddingExecutor);

                futures.add(future);
            }

            // 等待当前批次完成后再处理下一批次,避免过多并发
            try {
                CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                        .get(asyncConfig.getTaskTimeout(), TimeUnit.SECONDS);
                futures.clear();
            } catch (Exception e) {
                log.error("批次处理超时或失败: {}", e.getMessage(), e);
            }
        }

        // 批量更新所有处理完成的切片，减少锁竞争
        batchUpdateSlices(processedSlices);

        long duration = System.currentTimeMillis() - startTime;
        log.info("异步模式: 成功处理 {} 个切片，失败 {} 个，耗时 {} ms", processedCount.get(), failedCount.get(), duration);
    }

    /**
     * 批量更新切片状态，避免并发更新导致的锁等待超时
     */
    private void batchUpdateSlices(List<AiSliceEntity> slices) {
        if (slices.isEmpty()) {
            return;
        }

        int batchSize = 100;
        List<List<AiSliceEntity>> updateBatches = partitionList(new ArrayList<>(slices), batchSize);

        for (List<AiSliceEntity> batch : updateBatches) {
            try {
                for (AiSliceEntity slice : batch) {
                    sliceMapper.updateById(slice);
                }
            } catch (Exception e) {
                log.error("批量更新切片状态失败: {}", e.getMessage(), e);
            }
        }
    }

    /**
     * 将列表分批
     */
    private <T> List<List<T>> partitionList(List<T> list, int batchSize) {
        List<List<T>> batches = new ArrayList<>();
        int size = list.size();
        for (int i = 0; i < size; i += batchSize) {
            batches.add(list.subList(i, Math.min(i + batchSize, size)));
        }
        return batches;
    }

    /**
     * 处理单个切片的向量化
     *
     * @param slice          切片实体
     * @param documentEntity 文档实体
     * @param aiDataset      数据集配置
     * @param embeddingModel 向量化模型
     * @param embeddingStore 向量存储
     * @return 处理是否成功
     */
    private boolean processSlice(AiSliceEntity slice, AiDocumentEntity documentEntity, AiDatasetEntity aiDataset,
                                 DimensionAwareEmbeddingModel embeddingModel, EmbeddingStore<TextSegment> embeddingStore) {

        // 检查切片内容是否为空
        if (StrUtil.isBlank(slice.getContent())) {
            log.warn("切片内容为空，跳过向量化: {}", slice.getSliceId());
            slice.setSliceStatus(SliceStatusEnums.FAILED.getStatus());
            return false;
        }


        // 如果切片已经向量化，先删除旧的向量数据
        if (StrUtil.isNotBlank(slice.getQdrantId())) {
            removeExistingEmbedding(aiDataset, slice);
        }

        // 构建向量化内容
        String embeddingContent = buildEmbeddingContent(slice, documentEntity, aiDataset);

        // 执行向量化（传递 aiDataset 以支持模式判断）
        String vectorId = performEmbedding(embeddingContent, slice, documentEntity, aiDataset, embeddingModel, embeddingStore);

        if (StrUtil.isNotBlank(vectorId)) {
            slice.setSliceStatus(SliceStatusEnums.SLICED.getStatus());
            slice.setQdrantId(vectorId);
            return true;
        } else {
            slice.setSliceStatus(SliceStatusEnums.FAILED.getStatus());
            log.warn("切片向量化失败: sliceId={}, vectorId为空", slice.getSliceId());
            return false;
        }
    }

    /**
     * 构建向量化内容
     * <p>
     * 根据知识库模式和文档来源类型决定向量化内容的构建方式：
     * <ul>
     *     <li>客服模式(Q2Q) + Q&A来源: 直接返回切片内容（已是纯问题）</li>
     *     <li>其他情况: 文档名称 + 切片内容 + 可选摘要</li>
     * </ul>
     */
    private String buildEmbeddingContent(AiSliceEntity slice, AiDocumentEntity documentEntity,
                                         AiDatasetEntity aiDataset) {

        String knowledgeMode = aiDataset.getKnowledgeMode();
        boolean isQ2QMode = KnowledgeModeEnums.isServiceMode(knowledgeMode);
        boolean isQASource = isQASourceType(documentEntity.getSourceType());

        // Q2Q 模式的 Q&A 文档：直接返回切片内容（已是纯问题），不添加文档名称
        if (isQ2QMode && isQASource) {
            return slice.getContent();
        }

        // 其他情况：保持原有逻辑
        // 基础内容：文档名称 + 切片内容
        String content = String.format("%s\n%s", documentEntity.getName(), slice.getContent());

        // 如果配置了预摘要且条件满足，追加摘要信息
        if (shouldIncludeSummary(aiDataset, documentEntity)) {
            String summary = StrUtil.subSufByLength(documentEntity.getSummary(), 200);
            content = content + summary;
        }

        return content;
    }

    /**
     * 判断是否应该包含摘要
     * <p>
     * Q&A 类型（Excel QA 和手动问答）不需要包含摘要
     */
    private boolean shouldIncludeSummary(AiDatasetEntity aiDataset, AiDocumentEntity documentEntity) {
        return YesNoEnum.YES.getCode().equals(aiDataset.getPreSummary())
                && !isQASourceType(documentEntity.getSourceType())
                && StrUtil.isNotBlank(documentEntity.getSummary());
    }

    /**
     * 判断是否为 Q&A 来源类型（Excel QA 或手动问答）
     */
    private boolean isQASourceType(String sourceType) {
        return SourceTypeEnums.QA.getType().equals(sourceType)
                || SourceTypeEnums.MANUAL_QA.getType().equals(sourceType);
    }

    /**
     * 执行向量化并存储
     * <p>
     * 根据知识库模式决定向量化内容和元数据：
     * <ul>
     *     <li>客服模式(Q2Q) + Q&A来源: 向量化问题（content已是纯问题），答案从answerText获取</li>
     *     <li>其他情况: 向量化完整内容</li>
     * </ul>
     *
     * @param content        切片内容（Q&A来源时为纯问题）
     * @param slice          切片实体
     * @param documentEntity 文档实体
     * @param aiDataset      知识库配置
     * @param embeddingModel 向量化模型
     * @param embeddingStore 向量存储
     * @return 向量ID
     */
    private String performEmbedding(String content, AiSliceEntity slice, AiDocumentEntity documentEntity,
                                    AiDatasetEntity aiDataset, DimensionAwareEmbeddingModel embeddingModel,
                                    EmbeddingStore<TextSegment> embeddingStore) {

        String knowledgeMode = aiDataset.getKnowledgeMode();
        boolean isQ2QMode = KnowledgeModeEnums.isServiceMode(knowledgeMode);
        boolean isQASource = isQASourceType(documentEntity.getSourceType());

        // Q&A 来源的 content 已经是纯问题，直接使用

        // 执行向量化
        Response<Embedding> embeddingResponse = embeddingModel.embed(content);

        // 构建元数据
        Map<String, Object> metadataMap = new HashMap<>();
        // 根据模式设置不同的 type
        String docType = (isQ2QMode && isQASource)
                ? DocumentTypeEnums.QUESTION.getType()  // "1" - 客服模式
                : DocumentTypeEnums.ANSWER.getType();   // "0" - 通用模式

        metadataMap.put(DocumentTypeEnums.Fields.type, docType);
        metadataMap.put(AiSliceEntity.Fields.sliceId, slice.getSliceId().toString());
        metadataMap.put(AiDocumentEntity.Fields.datasetId, documentEntity.getDatasetId().toString());
        metadataMap.put(AiSliceEntity.Fields.documentId, documentEntity.getId().toString());
        metadataMap.put(AiDocumentEntity.Fields.sourceType, documentEntity.getSourceType());

        // 客服模式 + Q&A 来源: 将答案存入元数据，供检索时直接提取
        if (isQ2QMode && isQASource) {
            // 答案直接从结构化字段获取
            String answer = slice.getAnswerText();
            if (StrUtil.isNotBlank(answer)) {
                metadataMap.put(AiSliceEntity.Fields.answerText, answer);
            }
            // 如果切片有附图，也存入 metadata
            if (slice.getImages() != null && slice.getImages().length > 0) {
                metadataMap.put(AiSliceEntity.Fields.images, String.join(",", slice.getImages()));
            }
            // 存储 groupId 便于关联相似问法
            if (slice.getGroupId() != null) {
                metadataMap.put(AiSliceEntity.Fields.groupId, slice.getGroupId().toString());
            }
        }

        // 创建文本段落并存储向量
        TextSegment textSegment = TextSegment.textSegment(content, new Metadata(metadataMap));
        return embeddingStore.add(embeddingResponse.content(), textSegment);
    }

    /**
     * 删除已存在的向量数据
     */
    private void removeExistingEmbedding(AiDatasetEntity aiDataset, AiSliceEntity slice) {
        try {
            log.debug("删除已存在的向量数据: {}", slice.getSliceId());
            embeddingStoreService.delete(aiDataset.getCollectionName(), List.of(slice.getQdrantId()));
        } catch (Exception e) {
            log.warn("删除旧向量数据失败: {}", e.getMessage(), e);
        }
    }

}