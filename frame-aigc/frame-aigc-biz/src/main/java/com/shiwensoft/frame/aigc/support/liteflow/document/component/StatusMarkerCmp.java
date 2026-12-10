package com.shiwensoft.frame.aigc.support.liteflow.document.component;

import com.shiwensoft.frame.aigc.constant.FileParserStatusEnums;
import com.shiwensoft.frame.aigc.constant.SliceStatusEnums;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.support.liteflow.document.DocumentNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.document.context.DocumentContext;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import com.yomahub.liteflow.annotation.LiteflowMethod;
import com.yomahub.liteflow.core.NodeComponent;
import com.yomahub.liteflow.enums.LiteFlowMethodEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 状态标记组件
 * <p>
 * 负责更新文档处理状态，包括解析中、完成、失败等状态
 *
 * @author frame
 * @date 2025/12/18
 */
@Slf4j
@LiteflowComponent
@RequiredArgsConstructor
public class StatusMarkerCmp {

    private final AiDocumentMapper documentMapper;

    /**
     * 标记文档为解析中状态
     * <p>
     * 用于异步解析场景，表示文档正在等待外部解析服务处理
     * 根据解析状态动态设置对应的切片状态
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.MARK_PARSING)
    public void markParsing(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        AiDocumentEntity document = ctx.getDocumentEntity();

        // 根据解析状态设置对应的切片状态
        String sliceStatus = mapParseStatusToSliceStatus(ctx.getParseStatus());
        document.setSliceStatus(sliceStatus);
        documentMapper.updateById(document);

        log.info("文档 {} 标记为解析中状态: {}", document.getName(), sliceStatus);
    }

    /**
     * 将解析状态映射为切片状态
     */
    private String mapParseStatusToSliceStatus(FileParserStatusEnums parseStatus) {
        if (parseStatus == null) {
            return SliceStatusEnums.AI_PARSING.getStatus();
        }
        return switch (parseStatus) {
            case OCR_PARSING -> SliceStatusEnums.OCR_PARSING.getStatus();
            case ASYNC_PARSING -> SliceStatusEnums.ASYNC_PARSING.getStatus();
            default -> SliceStatusEnums.AI_PARSING.getStatus();
        };
    }

    /**
     * 标记文档处理完成
     * <p>
     * 文档已完成所有处理阶段：解析、切片、向量化
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.MARK_COMPLETED)
    public void markCompleted(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        AiDocumentEntity document = ctx.getDocumentEntity();

        document.setSliceStatus(SliceStatusEnums.SLICED.getStatus());
        documentMapper.updateById(document);

        ctx.markFlowEnd(true);
        log.info("文档 {} 处理完成", document.getName());
    }

    /**
     * 标记文档处理失败
     * <p>
     * 记录失败原因，方便后续重试或排查问题
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.MARK_FAILED)
    public void markFailed(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        AiDocumentEntity document = ctx.getDocumentEntity();

        document.setSliceStatus(SliceStatusEnums.FAILED.getStatus());
        // 收集失败原因
        String failReason = ctx.getParseError();
        if (failReason != null) {
            document.setSliceFailReason(failReason);
        }
        documentMapper.updateById(document);

        ctx.markFlowEnd(false);
        log.warn("文档 {} 处理失败: {}", document.getName(), failReason);
    }

}
