package com.shiwensoft.frame.aigc.support.liteflow.document.component;

import com.shiwensoft.frame.aigc.constant.SliceStatusEnums;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.mapper.AiSliceMapper;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.liteflow.document.DocumentNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.document.context.DocumentContext;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import com.yomahub.liteflow.annotation.LiteflowMethod;
import com.yomahub.liteflow.core.NodeComponent;
import com.yomahub.liteflow.enums.LiteFlowMethodEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

/**
 * 切片更新组件
 * <p>
 * 负责处理切片的更新操作，包括加载上下文和更新切片数据
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@LiteflowComponent
@RequiredArgsConstructor
public class UpdateSliceCmp {

    private final AiSliceMapper sliceMapper;

    private final AiDocumentMapper documentMapper;

    private final AiDatasetMapper datasetMapper;

    private final EmbeddingStoreService embeddingStoreService;

    /**
     * 根据切片加载文档和知识库信息
     * <p>
     * 从上下文中获取待更新的切片，加载对应的文档和知识库配置
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.LOAD_DOCUMENT_BY_SLICE)
    public void loadDocumentBySlice(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);

        AiSliceEntity updateSlice = ctx.getUpdateSlice();
        if (updateSlice == null || updateSlice.getSliceId() == null) {
            throw new RuntimeException("待更新的切片不能为空");
        }

        // 查询原切片获取 documentId
        AiSliceEntity existingSlice = sliceMapper.selectById(updateSlice.getSliceId());
        if (existingSlice == null) {
            throw new RuntimeException("切片不存在: " + updateSlice.getSliceId());
        }

        // 加载文档
        AiDocumentEntity document = documentMapper.selectById(existingSlice.getDocumentId());
        if (document == null) {
            throw new RuntimeException("文档不存在: " + existingSlice.getDocumentId());
        }
        ctx.setDocumentEntity(document);
        ctx.setDocumentId(document.getId());

        // 加载知识库配置
        AiDatasetEntity dataset = datasetMapper.selectById(document.getDatasetId());
        if (dataset == null) {
            throw new RuntimeException("知识库不存在: " + document.getDatasetId());
        }
        ctx.setDatasetEntity(dataset);

        // 保存原切片的 qdrantId 用于后续删除旧向量
        updateSlice.setDocumentId(existingSlice.getDocumentId());
        updateSlice.setQdrantId(existingSlice.getQdrantId());

        log.info("切片上下文加载完成: sliceId={}, documentName={}", updateSlice.getSliceId(), document.getName());
    }

    /**
     * 更新切片数据
     * <p>
     * 更新切片内容并设置为未向量化状态，删除旧的向量数据
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.UPDATE_SLICE_DATA)
    public void updateSliceData(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        ctx.markStageStart(DocumentNodeConstants.STAGE_UPDATE_SLICE);

        try {
            AiSliceEntity updateSlice = ctx.getUpdateSlice();
            AiDatasetEntity dataset = ctx.getDatasetEntity();

            // 删除旧的向量数据
            if (updateSlice.getQdrantId() != null) {
                try {
                    embeddingStoreService.delete(dataset.getCollectionName(), List.of(updateSlice.getQdrantId()));
                    log.debug("删除旧向量数据: {}", updateSlice.getQdrantId());
                } catch (Exception e) {
                    log.warn("删除旧向量数据失败: {}", e.getMessage());
                }
            }

            // 更新切片状态为未向量化
            updateSlice.setSliceStatus(SliceStatusEnums.UNSLICED.getStatus());
            updateSlice.setQdrantId(null);
            sliceMapper.updateById(updateSlice);

            // 将更新后的切片放入 context 的 slices 列表，供后续 embedSlices 使用
            AiSliceEntity refreshedSlice = sliceMapper.selectById(updateSlice.getSliceId());
            ctx.setSlices(List.of(refreshedSlice));

            ctx.markStageEnd(DocumentNodeConstants.STAGE_UPDATE_SLICE, true);
            log.info("切片数据更新完成: sliceId={}", updateSlice.getSliceId());

        } catch (Exception e) {
            log.error("切片数据更新失败", e);
            ctx.markStageEnd(DocumentNodeConstants.STAGE_UPDATE_SLICE, false);
            throw e;
        }
    }

}
