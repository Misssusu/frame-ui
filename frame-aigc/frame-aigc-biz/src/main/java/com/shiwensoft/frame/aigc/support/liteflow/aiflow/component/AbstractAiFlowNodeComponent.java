package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.ExecutionStatusEnums;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowOutputSink;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiParamDefinition;
import com.yomahub.liteflow.core.NodeComponent;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

/**
 * AI Flow LiteFlow 节点组件基类
 * <p>
 * 提供统一的:
 * - 上下文获取
 * - 节点定义访问
 * - 输入/输出变量处理
 * - 节点状态管理
 * - 执行时间统计
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
public abstract class AbstractAiFlowNodeComponent extends NodeComponent {

    // ==================== 上下文访问 ====================

    /**
     * 获取 AI Flow 执行上下文
     *
     * @return AiFlowContext 上下文
     */
    protected AiFlowContext getAiFlowContext() {
        return this.getContextBean(AiFlowContext.class);
    }

    /**
     * 获取当前节点定义
     * <p>
     * 通过 LiteFlow tag 获取 DSL nodeId，然后从上下文获取节点定义
     * EL 表达式格式: componentId.tag("dslNodeId")
     *
     * @return 当前节点定义
     */
    protected AiNodeDefinition getCurrentNodeDefinition() {
        // 通过 tag 获取 DSL 节点ID
        String dslNodeId = this.getTag();

        // 如果 tag 为空，尝试从 nodeId 解析（兼容旧格式）
        if (dslNodeId == null || dslNodeId.isEmpty()) {
            dslNodeId = extractDslNodeId(this.getNodeId());
        }

        AiFlowContext ctx = getAiFlowContext();
        ctx.setCurrentNodeId(dslNodeId);
        return ctx.getNodeDefinition(dslNodeId);
    }

    /**
     * 从 LiteFlow nodeId 提取 DSL nodeId
     * <p>
     * LiteFlow nodeId 格式: {componentType}_{dslNodeId}
     * 例如: aiflow_llm_node123 -> node123
     *
     * @param liteflowNodeId LiteFlow 组件ID
     * @return DSL 节点ID
     */
    protected String extractDslNodeId(String liteflowNodeId) {
        if (liteflowNodeId == null) {
            return null;
        }

        // 移除 aiflow_ 前缀后，再查找第一个下划线分隔节点类型和节点ID
        if (liteflowNodeId.startsWith(AiFlowNodeConstants.PREFIX)) {
            String withoutPrefix = liteflowNodeId.substring(AiFlowNodeConstants.PREFIX.length());
            int underscoreIndex = withoutPrefix.indexOf('_');
            if (underscoreIndex > 0) {
                return withoutPrefix.substring(underscoreIndex + 1);
            }
        }

        // 兼容直接使用 DSL nodeId 的情况
        return liteflowNodeId;
    }

    // ==================== 变量处理 ====================

    /**
     * 获取输入变量
     * <p>
     * 从上下文中提取节点所需的输入参数
     *
     * @param node    节点定义
     * @param context 执行上下文
     * @return 输入变量字典
     */
    protected Dict getInputVariables(AiNodeDefinition node, AiFlowContext context) {
        Dict variables = Dict.create();
        List<AiParamDefinition> inputParams = node.getInputParams();
        if (inputParams == null || inputParams.isEmpty()) {
            return variables;
        }
        inputParams.forEach(param -> variables.set(param.getName(), context.getVariable(param.getType())));
        return variables;
    }

    /**
     * 获取输出变量
     * <p>
     * 根据节点定义的输出参数类型，从执行结果中提取对应的值并进行类型转换
     *
     * @param node 节点定义
     * @param kv   执行结果
     * @return 输出变量字典
     */
    protected Dict getOutputVariables(AiNodeDefinition node, Dict kv) {
        Dict variables = Dict.create();
        List<AiParamDefinition> outputParams = node.getOutputParams();
        if (outputParams == null || outputParams.isEmpty()) {
            return variables;
        }

        outputParams.forEach(param -> {
            if (param.getName() != null) {
                String type = param.getType() != null ? param.getType().toLowerCase() : "string";
                // 根据参数类型进行类型转换
                switch (type) {
                    case "string":
                        variables.set(param.getName(), kv.getStr(param.getName()));
                        break;
                    case "int":
                        variables.set(param.getName(), kv.getInt(param.getName()));
                        break;
                    case "long":
                        variables.set(param.getName(), kv.getLong(param.getName()));
                        break;
                    case "double":
                    case "number":
                        variables.set(param.getName(), kv.getDouble(param.getName()));
                        break;
                    case "boolean":
                        variables.set(param.getName(), kv.getBool(param.getName()));
                        break;
                    default:
                        variables.set(param.getName(), kv.get(param.getName()));
                        break;
                }
            }
        });
        return variables;
    }

    /**
     * 保存输出变量到上下文
     *
     * @param node    节点定义
     * @param result  执行结果
     * @param context 执行上下文
     */
    protected void saveOutputVariables(AiNodeDefinition node, Dict result, AiFlowContext context) {
        if (result != null && !result.isEmpty()) {
            context.setVariables(node.getId(), result);
            context.recordLoopResult(node.getId(), result);
        }
    }

    // ==================== 节点状态管理 ====================

    /**
     * 更新节点执行状态 (成功)
     *
     * @param node     节点定义
     * @param duration 执行耗时(ms)
     * @param result   执行结果
     */
    protected void updateNodeStatusSuccess(AiNodeDefinition node, long duration, Dict result) {
        node.setStatus(ExecutionStatusEnums.SUCCESS.getValue());
        node.setDuration(duration);
        node.setOutput(result);

        // 更新 Token 统计
        int tokens = result != null ? result.get(FlowConstant.TOKENS, 0) : 0;
        if (tokens > 0) {
            node.setTokens(tokens);
            getAiFlowContext().addTokens(tokens);
        }

        // 添加到已执行节点列表
        getAiFlowContext().addExecutedNode(node);

        FlowOutputSink sink = getAiFlowContext().getOutputSink();
        if (sink != null) {
            sink.nodeDone(node, tokens > 0 ? tokens : null, duration);
        }
    }

    /**
     * 更新节点执行状态 (失败)
     *
     * @param node     节点定义
     * @param duration 执行耗时(ms)
     * @param error    错误信息
     */
    protected void updateNodeStatusError(AiNodeDefinition node, long duration, String error) {
        node.setStatus(ExecutionStatusEnums.ERROR.getValue());
        node.setDuration(duration);
        node.setError(error);

        // 添加到已执行节点列表
        getAiFlowContext().addExecutedNode(node);
    }

    // ==================== 模板方法 ====================

    /**
     * LiteFlow 组件入口方法
     * <p>
     * 模板方法模式：验证 -> 执行 -> 状态更新
     */
    @Override
    public void process() throws Exception {
        AiFlowContext ctx = getAiFlowContext();
        ctx.throwIfCurrentParallelBranchFailed();
        AiNodeDefinition node = getCurrentNodeDefinition();
        ctx.syncLoopVariables(node.getId(), getLoopIndex());
        long startTime = System.currentTimeMillis();

        log.debug("开始执行节点: {} (类型: {})", node.getId(), node.getType());

        try {
            // 标记节点为运行中
            node.setStatus(ExecutionStatusEnums.RUNNING.getValue());

            // 参数验证 (子类可重写)
            validateParams(node, ctx);

            // 调用子类实现的处理逻辑
            Dict result = doProcess(node, ctx);

            if (isStreamPlaceholder(result)) {
                log.debug("流式占位节点 {}，延迟收口", node.getId());
                return;
            }

            // 更新节点状态为成功
            long duration = System.currentTimeMillis() - startTime;
            updateNodeStatusSuccess(node, duration, result);

            // 保存输出变量到上下文
            saveOutputVariables(node, result, ctx);

            log.debug("节点执行成功: {} (耗时: {}ms)", node.getId(), duration);

        } catch (Exception e) {
            // 第一时间唤醒兄弟分支；当前正在执行的外部调用只能在返回后通过作用域检查停止。
            ctx.failCurrentParallelBranch(e);
            ctx.markNodeFailed(node.getId());
            // 更新节点状态为失败
            long duration = System.currentTimeMillis() - startTime;
            updateNodeStatusError(node, duration, e.getMessage());

            log.error("节点执行失败: {} - {}", node.getId(), e.getMessage(), e);
            throw e;
        }
    }

    /**
     * 参数验证
     * <p>
     * 子类可重写此方法添加特定的验证逻辑
     *
     * @param node    节点定义
     * @param context 执行上下文
     */
    protected void validateParams(AiNodeDefinition node, AiFlowContext context) {
        // 默认不做验证，子类可重写
    }

    /**
     * 执行节点具体逻辑
     * <p>
     * 由子类实现
     *
     * @param node    节点定义
     * @param context 执行上下文
     * @return 执行结果
     * @throws Exception 执行异常
     */
    protected abstract Dict doProcess(AiNodeDefinition node, AiFlowContext context) throws Exception;

    // ==================== 工具方法 ====================

    protected boolean isStreamPlaceholder(Dict result) {
        return result != null && FlowConstant.STREAM_PLACEHOLDER.equals(result.getStr(FlowConstant.CONTENT));
    }

}
