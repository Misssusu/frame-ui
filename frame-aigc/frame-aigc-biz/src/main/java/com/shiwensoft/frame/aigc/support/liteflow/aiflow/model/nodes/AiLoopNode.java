package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes;

import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * AI 循环节点，用于在工作流中重复执行单个业务节点。
 *
 * @author frame
 * @date 2025/01/24
 */
@Data
public class AiLoopNode {

    /**
     * 最大循环次数 限制循环执行的最大迭代次数，防止无限循环
     */
    private Integer maxIterations;

    /**
     * 循环体节点列表。保留列表结构兼容历史 DSL，当前仅允许一个业务节点。
     */
    private List<AiNodeDefinition> childNodes;

    /**
     * 历史子节点连接关系字段。单循环体节点场景下应保持为空。
     */
    private List<Map<String, Object>> childConnections;

    /**
     * 迭代变量名，用于在循环体节点中访问当前迭代索引，默认为 "index"，可通过 ${loop.index} 访问。
     */
    private String iterationVarName;

}
