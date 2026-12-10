package com.shiwensoft.frame.aigc.support.liteflow.document.component;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.constant.SliceStatusEnums;
import com.shiwensoft.frame.aigc.constant.SummaryStatusEnums;
import com.shiwensoft.frame.aigc.dto.AiDocumentDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.mapper.AiSliceMapper;
import com.shiwensoft.frame.aigc.support.handler.parse.UploadFileParseHandler;
import com.shiwensoft.frame.aigc.support.liteflow.document.DocumentNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.document.context.DocumentContext;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import com.yomahub.liteflow.annotation.LiteflowMethod;
import com.yomahub.liteflow.core.NodeComponent;
import com.yomahub.liteflow.enums.LiteFlowMethodEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Chunk 阶段组件
 * <p>
 * 负责文档切片，将解析后的文本分割成多个片段
 *
 * @author frame
 * @date 2025/12/18
 */
@Slf4j
@LiteflowComponent
@RequiredArgsConstructor
public class ChunkDocumentCmp {

    private final AiSliceMapper sliceMapper;

    private final AiDocumentMapper documentMapper;

    private final List<UploadFileParseHandler> parseHandlerList;

    /**
     * 切片文档
     * <p>
     * 根据配置的切片策略将文本分割成多个切片
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.CHUNK_DOCUMENT)
    public void chunkDocument(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        ctx.markStageStart(DocumentNodeConstants.STAGE_CHUNK);

        try {
            AiDocumentEntity document = ctx.getDocumentEntity();
            AiDatasetEntity dataset = ctx.getDatasetEntity();
            AiDocumentDTO dto = ctx.getInputPayload();
            String rawContent = ctx.getRawContent();
            List<String> contentList = ctx.getContentList();

            // 检查原始内容
            if (CollUtil.isEmpty(contentList) && StrUtil.isBlank(rawContent)) {
                log.warn("文档 {} 内容为空，跳过切片", document.getName());
                ctx.markStageEnd(DocumentNodeConstants.STAGE_CHUNK, false);
                return;
            }

            // 执行切片
            List<String> segments = contentList;
            if (CollUtil.isEmpty(segments)) {
                // 根据 parserType 获取对应的解析处理器
                UploadFileParseHandler handler = parseHandlerList.stream()
                        .filter(h -> h.getClass().getSimpleName().equals(ctx.getParserType()))
                        .findFirst()
                        .orElseGet(() -> {
                            log.warn("未找到 parserType={} 对应的解析处理器，使用默认处理器", ctx.getParserType());
                            return parseHandlerList.get(0);
                        });
                segments = handler.splitData(document, dataset, rawContent, dto);
            }

            // 检查切片结果
            if (CollUtil.isEmpty(segments)) {
                log.warn("文档 {} 切片结果为空", document.getName());
                document.setSliceStatus(SliceStatusEnums.FAILED.getStatus());
                document.setSliceFailReason("文件解析失败，资源不包含文本内容");
                documentMapper.updateById(document);
                ctx.markStageEnd(DocumentNodeConstants.STAGE_CHUNK, false);
                return;
            }

            // 批量保存切片
            List<AiSliceEntity> slices = new ArrayList<>();
            for (String content : segments) {
                if (StrUtil.isBlank(content)) {
                    continue;
                }

                AiSliceEntity slice = new AiSliceEntity();
                slice.setDocumentId(document.getId());
                slice.setContent(content);
                slice.setName(document.getName());
                slice.setSliceStatus(SliceStatusEnums.UNSLICED.getStatus());
                slice.setCharCount((long) content.length());
                slice.setCreateBy(document.getCreateBy());
                slice.setCreateTime(LocalDateTime.now());

                TenantBroker.runAs(document.getTenantId(), (tenantId) -> sliceMapper.insert(slice));
                slices.add(slice);
            }

            // 更新上下文
            ctx.setSlices(slices);

            // 更新文档状态
            document.setSummaryStatus(SummaryStatusEnums.UNSUMMARY.getStatus());
            document.setSliceStatus(SliceStatusEnums.SLICED.getStatus());
            document.setSliceCount((long) slices.size());
            documentMapper.updateById(document);

            ctx.markStageEnd(DocumentNodeConstants.STAGE_CHUNK, true);
            log.info("文档 {} 切片完成，共 {} 个切片", document.getName(), slices.size());
        } catch (Exception e) {
            log.error("文档切片失败", e);
            ctx.getDocumentEntity().setSliceStatus(SliceStatusEnums.FAILED.getStatus());
            ctx.getDocumentEntity().setSliceFailReason(e.getMessage());
            documentMapper.updateById(ctx.getDocumentEntity());
            ctx.markStageEnd("chunk", false);
            throw e;
        }
    }

    /**
     * 创建 QA 切片
     * <p>
     * 将 QA 问答对创建为切片，支持相似问法
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.CREATE_QA_SLICES)
    public void createQaSlices(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        ctx.markStageStart(DocumentNodeConstants.STAGE_CREATE_QA_SLICES);

        try {
            AiDocumentEntity document = ctx.getDocumentEntity();
            List<DocumentContext.QaItem> qaList = ctx.getQaList();


            if (CollUtil.isEmpty(qaList)) {
                log.warn("文档 {} QA列表为空", document.getName());
                ctx.markStageEnd(DocumentNodeConstants.STAGE_CREATE_QA_SLICES, false);
                return;
            }

            List<AiSliceEntity> slices = new ArrayList<>();

            for (DocumentContext.QaItem qa : qaList) {
                String question = qa.getQuestion();
                String answer = qa.getAnswer();


                if (StrUtil.isBlank(question)) {
                    continue;
                }

                // 支持问题按换行符分割
                List<String> questions = StrUtil.split(question, StrUtil.LF);
                Long groupId = IdUtil.getSnowflakeNextId();

                for (String q : questions) {
                    if (StrUtil.isBlank(q)) {
                        continue;
                    }

                    String trimmedQuestion = q.trim();
                    AiSliceEntity slice = new AiSliceEntity();
                    slice.setDocumentId(document.getId());
                    // 切片名称取问题前50字符
                    slice.setName(StrUtil.subPre(trimmedQuestion, 50));
                    // content 仅存问题，便于直接向量化
                    slice.setContent(trimmedQuestion);
                    // 答案独立存储
                    slice.setAnswerText(answer);
                    slice.setGroupId(groupId);
                    slice.setSliceStatus(SliceStatusEnums.UNSLICED.getStatus());
                    slice.setCharCount((long) trimmedQuestion.length());
                    slice.setCreateTime(LocalDateTime.now());

                    TenantBroker.runAs(document.getTenantId(), (tenantId) -> sliceMapper.insert(slice));
                    slices.add(slice);
                }

                // 处理相似问法
                if (CollUtil.isNotEmpty(qa.getSimilarQuestions())) {
                    for (String similar : qa.getSimilarQuestions()) {
                        if (StrUtil.isBlank(similar)) {
                            continue;
                        }

                        String trimmedSimilar = similar.trim();
                        AiSliceEntity slice = new AiSliceEntity();
                        slice.setDocumentId(document.getId());
                        slice.setName(StrUtil.subPre(trimmedSimilar, 50));
                        slice.setContent(trimmedSimilar);
                        slice.setAnswerText(answer);
                        slice.setGroupId(groupId);
                        slice.setSliceStatus(SliceStatusEnums.UNSLICED.getStatus());
                        slice.setCharCount((long) trimmedSimilar.length());
                        slice.setCreateTime(LocalDateTime.now());

                        TenantBroker.runAs(document.getTenantId(), (tenantId) -> sliceMapper.insert(slice));
                        slices.add(slice);
                    }
                }
            }

            // 更新上下文
            ctx.setSlices(slices);

            // 更新文档状态
            document.setSliceStatus(SliceStatusEnums.SLICED.getStatus());
            document.setSliceCount((long) slices.size());
            documentMapper.updateById(document);

            ctx.markStageEnd(DocumentNodeConstants.STAGE_CREATE_QA_SLICES, true);
            log.info("文档 {} QA切片完成，共 {} 个切片", document.getName(), slices.size());
        } catch (Exception e) {
            log.error("QA切片失败", e);
            ctx.markStageEnd(DocumentNodeConstants.STAGE_CREATE_QA_SLICES, false);
            throw e;
        }
    }

}
