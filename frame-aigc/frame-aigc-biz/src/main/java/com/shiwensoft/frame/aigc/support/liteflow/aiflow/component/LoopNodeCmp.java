package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.ExecutionStatusEnums;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiLoopNode;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import com.yomahub.liteflow.core.NodeForComponent;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

/**
 * 循环节点 LiteFlow 组件
 * <p>
 * 用于重复执行单个业务节点的节点
 * 继承 NodeForComponent 支持 FOR 表达式
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@LiteflowComponent(AiFlowNodeConstants.LOOP)
public class LoopNodeCmp extends NodeForComponent {

    /**
     * 返回循环次数
     * <p>
     * LiteFlow 会根据此返回值确定循环执行次数
     *
     * @return 循环次数
     * @throws Exception 执行异常
     */
    @Override
    public int processFor() throws Exception {
        AiFlowContext ctx = this.getContextBean(AiFlowContext.class);
        AiNodeDefinition node = getCurrentNodeDefinition(ctx);

        log.debug("初始化循环节点: {} (类型: {})", node.getId(), node.getType());

        try {
            // 标记节点为运行中
            node.setStatus(ExecutionStatusEnums.RUNNING.getValue());

            // 获取循环配置
            AiLoopNode config = node.getLoopParams();
            if (config == null || config.getMaxIterations() == null || config.getMaxIterations() <= 0) {
                throw FlowException.invalidParam("循环节点配置无效");
            }

            int maxIterations = config.getMaxIterations();

            // 初始化循环状态
            ctx.initLoop(node.getId(), maxIterations);

            // 设置输出
            Dict output = buildInitialOutput(maxIterations);
            node.setOutput(output);

            // 更新节点状态
            node.setStatus(ExecutionStatusEnums.SUCCESS.getValue());
            ctx.addExecutedNode(node);
            ctx.setVariables(node.getId(), output);

            log.info("循环节点 {} 初始化完成, 最大迭代次数: {}", node.getId(), maxIterations);
            return maxIterations;

        } catch (Exception e) {
            node.setStatus(ExecutionStatusEnums.ERROR.getValue());
            node.setError(e.getMessage());
            ctx.addExecutedNode(node);

            log.error("循环节点[{}]初始化失败", node.getId(), e);
            throw FlowException.nodeError(node.getId(), "[循环节点] -> " + e.getMessage());
        }
    }

    /**
     * 获取当前节点定义
     */
    private AiNodeDefinition getCurrentNodeDefinition(AiFlowContext ctx) {
        // 通过 tag 获取 DSL 节点ID
        String dslNodeId = this.getTag();
        // 如果 tag 为空，尝试从 nodeId 解析（兼容旧格式）
        if (dslNodeId == null || dslNodeId.isEmpty()) {
            dslNodeId = extractDslNodeId(this.getNodeId());
        }
        ctx.setCurrentNodeId(dslNodeId);
        return ctx.getNodeDefinition(dslNodeId);
    }

    /**
     * 从 LiteFlow nodeId 提取 DSL nodeId
     */
    private String extractDslNodeId(String liteflowNodeId) {
        if (liteflowNodeId == null) {
            return null;
        }
        if (liteflowNodeId.startsWith(AiFlowNodeConstants.PREFIX)) {
            String withoutPrefix = liteflowNodeId.substring(AiFlowNodeConstants.PREFIX.length());
            int underscoreIndex = withoutPrefix.indexOf('_');
            if (underscoreIndex > 0) {
                return withoutPrefix.substring(underscoreIndex + 1);
            }
        }
        return liteflowNodeId;
    }

    static Dict buildInitialOutput(int maxIterations) {
        return Dict.create()
                .set(FlowConstant.RESULTS, List.of())
                .set("iterations", maxIterations)
                .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
    }

}
