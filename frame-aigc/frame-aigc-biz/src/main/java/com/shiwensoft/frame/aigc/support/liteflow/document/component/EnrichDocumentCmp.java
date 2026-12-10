package com.shiwensoft.frame.aigc.support.liteflow.document.component;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.SourceTypeEnums;
import com.shiwensoft.frame.aigc.constant.SummaryStatusEnums;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.service.AiNoMemoryStreamAssistantService;
import com.shiwensoft.frame.aigc.support.liteflow.document.DocumentNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.document.context.DocumentContext;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.provider.TagClassifierProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import com.yomahub.liteflow.annotation.LiteflowMethod;
import com.yomahub.liteflow.core.NodeComponent;
import com.yomahub.liteflow.enums.LiteFlowMethodEnum;
import dev.langchain4j.classification.TextClassifier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.KNOWLEDGE_RAG_SUMMARY;

/**
 * Enrich 阶段组件
 * <p>
 * 负责文档增强处理，包括摘要生成和标签分类
 *
 * @author frame
 * @date 2025/12/18
 */
@Slf4j
@LiteflowComponent
@RequiredArgsConstructor
public class EnrichDocumentCmp {

    private final ModelProvider modelProvider;

    private final AiDocumentMapper documentMapper;

    private final AiDatasetMapper datasetMapper;

    private final TagClassifierProvider classifierProvider;

    private final AiKnowledgeProperties knowledgeProperties;

    /**
     * 生成文档摘要
     * <p>
     * 使用 AI 模型对文档内容进行摘要
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.SUMMARY_DOCUMENT)
    public void summaryDocument(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        AiDocumentEntity document = ctx.getDocumentEntity();
        AiDatasetEntity dataset = ctx.getDatasetEntity();

        // 检查是否开启文档摘要功能
        if (YesNoEnum.NO.getCode().equals(dataset.getPreSummary())) {
            log.debug("知识库未开启预摘要功能，跳过");
            return;
        }

        // QA 类型文档不需要摘要
        if (SourceTypeEnums.QA.getType().equals(document.getSourceType())
                || SourceTypeEnums.MANUAL_QA.getType().equals(document.getSourceType())) {
            log.debug("QA 类型文档不生成摘要");
            return;
        }

        ctx.markStageStart(DocumentNodeConstants.STAGE_SUMMARY);

        try {
            // 获取切片内容
            List<AiSliceEntity> slices = ctx.getSlices();
            if (CollUtil.isEmpty(slices)) {
                log.warn("文档 {} 没有切片，跳过摘要", document.getName());
                ctx.markStageEnd(DocumentNodeConstants.STAGE_SUMMARY, false);
                return;
            }

            // 合并切片内容
            String documentContent = slices.stream().map(AiSliceEntity::getContent).collect(Collectors.joining(StrUtil.LF));

            // 获取摘要模型
            AiNoMemoryStreamAssistantService assistantService = modelProvider
                    .getAiNoMemoryStreamAssistant(dataset.getSummaryModel())
                    .getValue();

            // 生成摘要
            String prompt = PromptBuilder.render(KNOWLEDGE_RAG_SUMMARY,
                    Map.of(AiDocumentEntity.Fields.summary,
                            StrUtil.subSufByLength(documentContent, knowledgeProperties.getMaxSummary())));

            Mono<String> resultFlux = assistantService.chat(prompt).reduce(StrUtil.EMPTY, (acc, value) -> acc + value);

            // 处理 R1 模型的思维链标记
            String summary = Objects.requireNonNull(resultFlux.block()).replaceAll("<think>[\\s\\S]*?</think>",
                    StrUtil.EMPTY);

            // 更新文档摘要
            document.setSummary(document.getName() + summary);
            document.setSummaryStatus(SummaryStatusEnums.SUMMARYED.getStatus());
            documentMapper.updateById(document);

            ctx.setSummary(summary);
            ctx.markStageEnd(DocumentNodeConstants.STAGE_SUMMARY, true);
            log.info("文档 {} 摘要生成完成", document.getName());
        } catch (Exception e) {
            log.warn("文档 {} 摘要生成失败: {}", document.getName(), e.getMessage());
            document.setSummaryFailReason(e.getMessage());
            document.setSummaryStatus(SummaryStatusEnums.FAILED.getStatus());
            documentMapper.updateById(document);
            ctx.markStageEnd(DocumentNodeConstants.STAGE_SUMMARY, false);
            // 摘要失败不影响整体流程，不抛异常
        }
    }

    /**
     * 生成文档标签
     * <p>
     * 使用向量分类器对文档进行自动标签分类
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.TAG_DOCUMENT)
    public void tagDocument(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        AiDocumentEntity document = ctx.getDocumentEntity();

        // 文档已有标签，跳过 AI 自动打标签
        if (!ArrayUtil.isEmpty(document.getTags())) {
            log.debug("文档 {} 已有标签，跳过", document.getName());
            return;
        }

        // 获取最新的知识库配置
        AiDatasetEntity dataset = datasetMapper.selectById(document.getDatasetId());

        // 知识库没有设置标签，跳过 AI 自动打标签
        if (ArrayUtil.isEmpty(dataset.getTags())) {
            log.debug("知识库未设置标签，跳过");
            return;
        }

        ctx.markStageStart(DocumentNodeConstants.STAGE_TAG);

        try {
            // 获取切片内容
            List<AiSliceEntity> slices = ctx.getSlices();
            if (CollUtil.isEmpty(slices)) {
                log.warn("文档 {} 没有切片，跳过打标签", document.getName());
                ctx.markStageEnd(DocumentNodeConstants.STAGE_TAG, false);
                return;
            }

            // 合并切片内容
            String documentContent = slices.stream().map(AiSliceEntity::getContent).collect(Collectors.joining(StrUtil.LF));

            // 获取分类器
            TextClassifier<String> classifier = classifierProvider.getClassify(document.getDatasetId().toString(),
                    CollUtil.toList(dataset.getTags()));

            // 执行分类
            List<String> classified = classifier.classify(
                    StrUtil.subPre(documentContent, knowledgeProperties.getInMemorySearch().getMaxSegmentSizeInChars()));

            if (CollUtil.isEmpty(classified)) {
                log.debug("文档 {} 未匹配到标签", document.getName());
                ctx.markStageEnd(DocumentNodeConstants.STAGE_TAG, false);
                return;
            }

            // 更新文档标签
            document.setTags(classified.toArray(String[]::new));
            documentMapper.updateById(document);

            ctx.setTags(classified);
            ctx.markStageEnd(DocumentNodeConstants.STAGE_TAG, true);
            log.info("文档 {} 标签生成完成: {}", document.getName(), classified);
        } catch (Exception e) {
            log.warn("文档 {} 标签生成失败: {}", document.getName(), e.getMessage());
            ctx.markStageEnd(DocumentNodeConstants.STAGE_TAG, false);
            // 标签失败不影响整体流程，不抛异常
        }
    }

}
