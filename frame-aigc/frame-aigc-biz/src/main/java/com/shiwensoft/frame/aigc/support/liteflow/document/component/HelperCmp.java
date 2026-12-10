package com.shiwensoft.frame.aigc.support.liteflow.document.component;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.constant.KnowledgeModeEnums;
import com.shiwensoft.frame.aigc.dto.AiDocumentDTO;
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
import feign.Response;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 辅助操作组件
 * <p>
 * 提供文档加载、状态清理、模式校验等辅助功能
 *
 * @author frame
 * @date 2025/12/18
 */
@Slf4j
@LiteflowComponent
@RequiredArgsConstructor
public class HelperCmp {

    private final AiDocumentMapper documentMapper;

    private final AiDatasetMapper datasetMapper;

    private final AiSliceMapper sliceMapper;

    private final RemoteFileService remoteFileService;

    private final EmbeddingStoreService embeddingStoreService;

    /**
     * 加载文档
     * <p>
     * 用于重试流程，根据文档ID加载完整的文档和知识库信息
     */
    @SneakyThrows
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.LOAD_DOCUMENT)
    public void loadDocument(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);

        Long documentId = ctx.getDocumentId();
        if (documentId == null) {
            AiDocumentDTO dto = ctx.getInputPayload();
            if (dto != null) {
                documentId = dto.getId();
            }
        }

        if (documentId == null) {
            throw new RuntimeException("文档ID不能为空");
        }

        // 加载文档
        AiDocumentEntity document = documentMapper.selectById(documentId);
        if (document == null) {
            throw new RuntimeException("文档不存在: " + documentId);
        }
        ctx.setDocumentEntity(document);
        ctx.setDocumentId(documentId);

        // 加载知识库配置
        AiDatasetEntity dataset = datasetMapper.selectById(document.getDatasetId());
        if (dataset == null) {
            throw new RuntimeException("知识库不存在: " + document.getDatasetId());
        }
        ctx.setDatasetEntity(dataset);

        // 如果有文件URL，下载文件流
        if (StrUtil.isNotBlank(document.getFileUrl())) {
            Response response = remoteFileService.getFile(document.getFileUrl());
            ctx.setFileInputStream(response.body().asInputStream());
            ctx.setFileExtName(document.getFileType());
        }

        log.info("文档加载完成: {}", document.getName());
    }

    /**
     * 清除历史状态
     * <p>
     * 用于重试流程，清除文档之前的切片数据和向量数据
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.CLEAR_PREVIOUS_STATE)
    public void clearPreviousState(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        AiDocumentEntity document = ctx.getDocumentEntity();
        AiDatasetEntity dataset = ctx.getDatasetEntity();

        // 查询现有切片
        List<AiSliceEntity> existingSlices = sliceMapper.selectList(
                Wrappers.<AiSliceEntity>lambdaQuery().eq(AiSliceEntity::getDocumentId, document.getId()));

        if (CollUtil.isNotEmpty(existingSlices)) {
            // 从向量库中删除
            List<String> qdrantIdList = existingSlices.stream()
                    .map(AiSliceEntity::getQdrantId)
                    .filter(Objects::nonNull)
                    .toList();

            if (CollUtil.isNotEmpty(qdrantIdList)) {
                try {
                    embeddingStoreService.delete(dataset.getCollectionName(), qdrantIdList);
                    log.info("清除向量数据: {} 条", qdrantIdList.size());
                } catch (Exception e) {
                    log.warn("清除向量数据失败: {}", e.getMessage());
                }
            }

            // 从数据库中删除切片
            List<Long> sliceIdList = existingSlices.stream().map(AiSliceEntity::getSliceId).toList();
            sliceMapper.deleteByIds(sliceIdList);
            log.info("清除切片数据: {} 条", sliceIdList.size());
        }

        // 清理 Neo4j 图谱数据
        try {
            embeddingStoreService.deleteByDocumentId(dataset.getCollectionName(), document.getId());
            log.info("清除图谱数据: documentId={}", document.getId());
        } catch (Exception e) {
            log.warn("清除图谱数据失败: {}", e.getMessage());
        }

        // 重置文档状态
        document.setSliceFailReason(null);
        document.setSummaryFailReason(null);
        document.setGraphStatus(null);
        documentMapper.updateById(document);

        log.info("文档 {} 历史状态已清除", document.getName());
    }

    /**
     * 从切片恢复 QA 数据
     * <p>
     * 用于手动问答重试流程，从现有切片中恢复 QA 数据
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.LOAD_QA_FROM_SLICES)
    public void loadQaFromSlices(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        AiDocumentEntity document = ctx.getDocumentEntity();

        // 查询现有切片
        List<AiSliceEntity> existingSlices = sliceMapper.selectList(
                Wrappers.<AiSliceEntity>lambdaQuery()
                        .eq(AiSliceEntity::getDocumentId, document.getId())
                        .orderByAsc(AiSliceEntity::getGroupId)
                        .orderByAsc(AiSliceEntity::getSliceId));

        if (CollUtil.isEmpty(existingSlices)) {
            log.warn("文档 {} 没有找到切片数据", document.getName());
            return;
        }

        // 按 groupId 分组恢复 QA 数据
        List<DocumentContext.QaItem> qaList = new ArrayList<>();
        Long currentGroupId = null;
        DocumentContext.QaItem currentQa = null;
        List<String> similarQuestions = new ArrayList<>();

        for (AiSliceEntity slice : existingSlices) {
            Long groupId = slice.getGroupId();

            // 新的分组
            if (currentGroupId == null || !currentGroupId.equals(groupId)) {
                // 保存之前的 QA
                if (currentQa != null) {
                    currentQa.setSimilarQuestions(new ArrayList<>(similarQuestions));
                    qaList.add(currentQa);
                    similarQuestions.clear();
                }

                // 创建新的 QA
                currentQa = new DocumentContext.QaItem();
                currentQa.setQuestion(slice.getContent());
                currentQa.setAnswer(slice.getAnswerText());
                currentGroupId = groupId;
            } else {
                // 同一分组的其他问题作为相似问法
                similarQuestions.add(slice.getContent());
            }
        }

        // 保存最后一个 QA
        if (currentQa != null) {
            currentQa.setSimilarQuestions(new ArrayList<>(similarQuestions));
            qaList.add(currentQa);
        }

        ctx.setQaList(qaList);
        log.info("从切片恢复 QA 数据: {} 条问答", qaList.size());
    }

    /**
     * 校验 QA 模式
     * <p>
     * 用于手动问答流程，验证知识库是否为客服模式
     * 在 ingestManualQa 之前执行，需要从 inputPayload 中获取 datasetId 加载知识库
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.VALIDATE_QA_MODE)
    public void validateQaMode(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);

        // 如果 dataset 未加载，从 inputPayload 中获取 datasetId 加载
        AiDatasetEntity dataset = ctx.getDatasetEntity();
        if (dataset == null) {
            AiDocumentDTO dto = ctx.getInputPayload();
            if (dto == null || dto.getDatasetId() == null) {
                throw new RuntimeException("知识库ID不能为空");
            }
            dataset = datasetMapper.selectById(dto.getDatasetId());
            if (dataset == null) {
                throw new RuntimeException("知识库不存在: " + dto.getDatasetId());
            }
            ctx.setDatasetEntity(dataset);
        }

        if (!KnowledgeModeEnums.isServiceMode(dataset.getKnowledgeMode())) {
            throw new RuntimeException("当前知识库非客服模式，不支持手动问答");
        }

        log.debug("QA 模式校验通过: {}", dataset.getName());
    }

}
