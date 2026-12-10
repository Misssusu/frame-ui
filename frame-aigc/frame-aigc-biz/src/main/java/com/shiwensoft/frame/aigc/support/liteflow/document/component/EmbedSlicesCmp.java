package com.shiwensoft.frame.aigc.support.liteflow.document.component;

import cn.hutool.core.collection.CollUtil;
import com.shiwensoft.frame.aigc.constant.SliceStatusEnums;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.EmbeddingStrategy;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.StrategyFactory;
import com.shiwensoft.frame.aigc.support.liteflow.document.DocumentNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.document.context.DocumentContext;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import com.yomahub.liteflow.annotation.LiteflowMethod;
import com.yomahub.liteflow.core.NodeComponent;
import com.yomahub.liteflow.enums.LiteFlowMethodEnum;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

/**
 * Embed 阶段组件
 * <p>
 * 负责将文档切片进行向量化处理，支持多种向量存储策略
 *
 * @author frame
 * @date 2025/12/18
 */
@Slf4j
@LiteflowComponent
@RequiredArgsConstructor
public class EmbedSlicesCmp {

    private final EmbeddingStoreService embeddingStoreService;

    private final AiDocumentMapper documentMapper;

    private final StrategyFactory strategyFactory;

    /**
     * 向量化切片
     * <p>
     * 使用策略模式处理不同类型向量存储的向量化逻辑
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.EMBED_SLICES)
    public void embedSlices(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        ctx.markStageStart(DocumentNodeConstants.STAGE_EMBED);

        try {
            AiDocumentEntity document = ctx.getDocumentEntity();
            AiDatasetEntity dataset = ctx.getDatasetEntity();
            List<AiSliceEntity> slices = ctx.getSlices();


            // 检查切片列表
            if (CollUtil.isEmpty(slices)) {
                log.warn("文档 {} 没有切片，跳过向量化", document.getName());
                ctx.markStageEnd(DocumentNodeConstants.STAGE_EMBED, false);
                return;
            }

            // 获取向量存储实例
            EmbeddingStore<TextSegment> embeddingStore = embeddingStoreService
                    .embeddingStore(dataset.getCollectionName());

            // 获取合适的向量化策略
            EmbeddingStrategy embeddingStrategy = strategyFactory.getEmbeddingStrategy(embeddingStore);

            log.debug("使用向量化策略: {} 处理文档: {}", embeddingStrategy.getClass().getSimpleName(),
                    document.getName());

            // 执行向量化处理
            embeddingStrategy.processEmbedding(document, dataset, slices, embeddingStore);

            // 更新文档状态
            document.setSliceStatus(SliceStatusEnums.SLICED.getStatus());
            documentMapper.updateById(document);

            ctx.markStageEnd(DocumentNodeConstants.STAGE_EMBED, true);
            log.info("文档 {} 向量化完成，处理切片数: {}", document.getName(), slices.size());
        } catch (Exception e) {
            log.error("文档向量化失败", e);
            ctx.getDocumentEntity().setSliceStatus(SliceStatusEnums.FAILED.getStatus());
            ctx.getDocumentEntity().setSliceFailReason(e.getMessage());
            documentMapper.updateById(ctx.getDocumentEntity());
            ctx.markStageEnd(DocumentNodeConstants.STAGE_EMBED, false);
            throw e;
        }
    }

}
