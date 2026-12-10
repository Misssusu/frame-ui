package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes;

import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiParamDefinition;
import lombok.Data;

import java.util.List;

/**
 * 子智能体节点配置
 * <p>
 * 用于阻塞调用其他 AI Flow，并将开始节点参数映射到子流程执行参数
 *
 * @author frame
 * @date 2026/04/21
 */
@Data
public class AiSubFlowNode {

    /**
     * 目标子流程ID
     */
    private Long flowId;

    /**
     * 目标子流程名称
     */
    private String flowName;

    /**
     * 是否正在流式传输 - 标记是否采用流式输出模式
     */
    private boolean stream = true;

    /**
     * 子流程开始节点参数映射
     */
    private List<AiParamDefinition> paramMappings;

}
