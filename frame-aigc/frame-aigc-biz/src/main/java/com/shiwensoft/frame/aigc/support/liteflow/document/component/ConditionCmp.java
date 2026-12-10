package com.shiwensoft.frame.aigc.support.liteflow.document.component;

import com.shiwensoft.frame.aigc.support.liteflow.document.DocumentNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.document.context.DocumentContext;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import com.yomahub.liteflow.annotation.LiteflowMethod;
import com.yomahub.liteflow.core.NodeComponent;
import com.yomahub.liteflow.enums.LiteFlowMethodEnum;
import com.yomahub.liteflow.enums.NodeTypeEnum;
import lombok.extern.slf4j.Slf4j;

/**
 * 条件判断组件
 * <p>
 * 提供流程中的条件判断逻辑，用于 IF 和 SWITCH 节点
 *
 * @author frame
 * @date 2025/12/18
 */
@Slf4j
@LiteflowComponent
public class ConditionCmp {

    /**
     * 判断是否为异步解析器
     * <p>
     * 用于文件上传流程中判断是否需要等待异步回调
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS_BOOLEAN, nodeId = DocumentNodeConstants.IS_ASYNC_PARSER,
            nodeType = NodeTypeEnum.BOOLEAN)
    public boolean isAsyncParser(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        boolean isAsync = ctx.isAsyncParser();
        log.debug("判断是否异步解析器: {}", isAsync);
        return isAsync;
    }

    /**
     * 判断解析是否成功
     * <p>
     * 用于判断文档解析是否完成，决定是否继续后续切片处理
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS_BOOLEAN, nodeId = DocumentNodeConstants.PARSE_SUCCESS,
            nodeType = NodeTypeEnum.BOOLEAN)
    public boolean parseSuccess(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        boolean success = ctx.isParseSuccess();
        log.debug("判断解析是否成功: {}", success);
        return success;
    }

    /**
     * 获取文档状态路由键
     * <p>
     * 用于重试流程中根据文档当前状态决定从哪个阶段开始重试
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS_SWITCH, nodeId = DocumentNodeConstants.DOCUMENT_STATE,
            nodeType = NodeTypeEnum.SWITCH)
    public String documentState(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        String routeKey = ctx.getRetryRouteKey();
        log.debug("获取文档状态路由键: {}", routeKey);
        return routeKey;
    }

}
