package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import cn.hutool.core.lang.Dict;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;

/**
 * AI Flow 对外输出抽象。
 */
public interface FlowOutputSink {

    /**
     * 绑定当前流程上下文。
     * @param ctx 流程上下文
     */
    void attachContext(AiFlowContext ctx);

    /**
     * 输出文本片段。
     * @param text 文本片段
     */
    void chunk(String text);

    /**
     * 输出思考内容。
     * @param text 思考内容
     */
    void thinking(String text);

    /**
     * 节点完成事件。
     * @param node 节点
     * @param tokens token 数
     * @param duration 耗时
     */
    void nodeDone(AiNodeDefinition node, Integer tokens, Long duration);

    /**
     * 全局错误。
     * @param message 错误信息
     */
    void error(String message);

    /**
     * 输出带失败节点的错误；默认忽略节点 ID，SSE 输出会把它写入 ERROR 事件。
     * @param message 错误信息
     * @param nodeId 失败节点 ID，无法确定时为 null
     */
    default void error(String message, String nodeId) {
        error(message);
    }

    /**
     * 流程完成。
     * @param finalResult 最终结果
     */
    void complete(Dict finalResult);

}
