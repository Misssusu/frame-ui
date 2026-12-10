package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * AI Flow 流式事件。
 *
 * @author frame
 * @date 2026-04-29
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "AI Flow 流式事件")
public class AiFlowEvent {

    /**
     * AI Flow 流式事件类型。
     */
    public enum Type {
        /**
         * 内容片段事件。
         */
        CONTENT,

        /**
         * 思考内容片段事件。
         */
        THINKING,

        /**
         * 节点执行完成事件。
         */
        NODE_DONE,

        /**
         * 流程执行完成事件。
         */
        FLOW_DONE,

        /**
         * 流程执行错误事件。
         */
        ERROR,

        /**
         * 保活心跳事件。
         */
        HEARTBEAT
    }

    /**
     * 事件类型。
     */
    @Schema(description = "事件类型")
    private Type type;

    /**
     * 流程ID。
     */
    @Schema(description = "流程ID")
    private Long flowId;

    /**
     * 节点ID。
     */
    @Schema(description = "节点ID")
    private String nodeId;

    /**
     * 节点类型。
     */
    @Schema(description = "节点类型")
    private String nodeType;

    /**
     * 输出内容片段。
     */
    @Schema(description = "输出内容")
    private String content;

    /**
     * 是否为思考内容。
     */
    @Schema(description = "是否思考内容")
    private Boolean thinking;

    /**
     * 已执行节点列表。
     */
    @Schema(description = "已执行节点列表")
    private List<AiNodeDefinition> nodes;

    /**
     * 流程最终结果。
     */
    @Schema(description = "流程最终结果")
    private Object result;

    /**
     * Token 使用量，可为单节点用量或流程累计用量。
     */
    @Schema(description = "Token 使用量")
    private Object tokens;

    /**
     * 执行耗时，单位为毫秒。
     */
    @Schema(description = "执行耗时")
    private Long duration;

    /**
     * 错误信息。
     */
    @Schema(description = "错误信息")
    private String error;

    /**
     * 事件时间戳，单位为毫秒。
     */
    @Schema(description = "事件时间戳")
    private Long timestamp;

}
