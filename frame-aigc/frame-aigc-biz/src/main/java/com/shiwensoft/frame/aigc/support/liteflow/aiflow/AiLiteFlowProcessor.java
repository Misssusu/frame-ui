package com.shiwensoft.frame.aigc.support.liteflow.aiflow;

import com.shiwensoft.frame.aigc.dto.AiFlowExecuteDTO;
import com.shiwensoft.frame.aigc.entity.AiFlowEntity;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.ExecutionStatusEnums;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.BlockingFlowOutputSink;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowCompiler;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowOutputSink;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowDSLDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowExecuteResult;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.processor.AiFlowProcessor;
import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.flow.LiteflowResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.Optional;

import static com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.NodeTypeConstants.START;

/**
 * AI Flow LiteFlow 处理器
 * <p>
 * 基于 LiteFlow 框架实现的 AI 工作流执行器
 * 替代原有的 DFS 深度优先搜索执行引擎
 * <p>
 * 执行流程:
 * 1. 使用 AiFlowChainBuilder 将 JSON DSL 转换为 LiteFlow EL 表达式
 * 2. 初始化 AiFlowContext 上下文（继承 FlowContextHolder 保持流式能力）
 * 3. 通过 FlowExecutor 执行 LiteFlow Chain
 * 4. 从上下文收集执行结果返回 AiFlowExecuteResult
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@Primary
@Service("liteflowAiFlowProcessor")
@RequiredArgsConstructor
public class AiLiteFlowProcessor implements AiFlowProcessor {

    /**
     * LiteFlow 流程执行器
     */
    private final FlowExecutor flowExecutor;

    /**
     * DSL 到 LiteFlow Chain 构建器
     */
    private final AiFlowChainBuilder chainBuilder;

    /**
     * 执行工作流
     * <p>
     * 1. 初始化执行上下文
     * 2. 构建 LiteFlow Chain（DSL → EL 表达式）
     * 3. 执行 Chain
     * 4. 收集执行结果并返回
     *
     * @param flow           工作流实体
     * @param dsl            工作流 DSL 定义
     * @param flowExecuteDTO 执行请求参数
     * @return 执行结果
     */
    @Override
    public AiFlowExecuteResult execute(AiFlowEntity flow, AiFlowDSLDefinition dsl, AiFlowExecuteDTO flowExecuteDTO) {
        return execute(flow, dsl, flowExecuteDTO, new BlockingFlowOutputSink());
    }

    @Override
    public AiFlowExecuteResult execute(AiFlowEntity flow, AiFlowDSLDefinition dsl, AiFlowExecuteDTO flowExecuteDTO,
                                       FlowOutputSink sink) {
        long startTime = System.currentTimeMillis();
        String chainName = null;
        FlowOutputSink outputSink = sink != null ? sink : new BlockingFlowOutputSink();

        try {
            // 1. 验证 DSL
            validateDSL(dsl);

            // 2. 创建并初始化执行上下文
            AiFlowContext context = createContext(flow, dsl, flowExecuteDTO, outputSink);
            FlowCompiler.compile(context, dsl);
            outputSink.attachContext(context);

            // 3. 初始化开始节点参数
            initStartNodeParameters(dsl, context, flowExecuteDTO);

            // 4. 构建 LiteFlow Chain (DSL → EL 表达式)
            chainName = chainBuilder.buildChain(flow.getId(), dsl);
            log.info("AI Flow 开始执行: flowId={}, chainName={}", flow.getId(), chainName);

            // 5. 执行 Chain
            LiteflowResponse response = flowExecutor.execute2Resp(chainName, null, context);

            // 6. 处理执行结果
            return handleResponse(response, context, startTime);

        } catch (FlowException e) {
            log.error("AI Flow 执行失败: flowId={}, error={}", flow.getId(), e.getMessage());
            outputSink.error(e.getMessage());
            return buildErrorResult(e.getMessage(), startTime);
        } catch (Exception e) {
            log.error("AI Flow 执行异常: flowId={}", flow.getId(), e);
            String message = "流程执行异常: " + e.getMessage();
            outputSink.error(message);
            return buildErrorResult(message, startTime);
        } finally {
            // 清理动态创建的 Chain
            if (chainName != null) {
                chainBuilder.destroyChain(chainName);
            }
        }
    }

    /**
     * 验证 DSL 定义
     */
    private void validateDSL(AiFlowDSLDefinition dsl) {
        if (dsl == null || dsl.getNodes() == null || dsl.getNodes().isEmpty()) {
            throw FlowException.invalidFlow("DSL 定义无效或节点列表为空");
        }

        // 验证 START 节点存在
        boolean hasStartNode = dsl.getNodes()
                .stream()
                .anyMatch(node -> START.equalsIgnoreCase(node.getType()));

        if (!hasStartNode) {
            throw FlowException.invalidFlow("未找到 START 节点");
        }
    }

    /**
     * 创建并初始化执行上下文
     */
    private AiFlowContext createContext(AiFlowEntity flow, AiFlowDSLDefinition dsl, AiFlowExecuteDTO flowExecuteDTO,
                                        FlowOutputSink sink) {
        // 创建上下文
        AiFlowContext context = new AiFlowContext(flow.getId(), flow.getType());

        // 初始化 DSL 映射
        context.initFromDSL(dsl);

        // 设置执行参数
        context.setParameters(flowExecuteDTO.getParams());
        context.setEnvs(flowExecuteDTO.getEnvs());
        context.setAiFlowExecuteDTO(flowExecuteDTO);
        context.setConversationId(flowExecuteDTO.getConversationId());
        context.setOutputSink(sink);

        return context;
    }

    /**
     * 初始化开始节点参数
     * <p>
     * 将输入参数设置到开始节点的变量空间
     */
    private void initStartNodeParameters(AiFlowDSLDefinition dsl, AiFlowContext context,
                                         AiFlowExecuteDTO flowExecuteDTO) {
        // 查找 START 节点
        AiNodeDefinition startNode = dsl.getNodes()
                .stream()
                .filter(node -> START.equalsIgnoreCase(node.getType()))
                .findFirst()
                .orElseThrow(() -> FlowException.invalidFlow("未找到 START 节点"));

        // 设置开始节点参数到上下文
        Optional.ofNullable(startNode.getInputParams())
                .orElseGet(Collections::emptyList)
                .stream()
                .filter(param -> flowExecuteDTO.getParams().containsKey(param.getType()))
                .forEach(param -> context.setVariable(startNode.getId(), param.getType(),
                        flowExecuteDTO.getParams().get(param.getType())));
    }

    /**
     * 处理执行响应
     */
    private AiFlowExecuteResult handleResponse(LiteflowResponse response, AiFlowContext context, long startTime) {
        AiFlowExecuteResult result = new AiFlowExecuteResult();

        if (response.isSuccess()) {
            // 执行成功
            result.setExecuted(ExecutionStatusEnums.SUCCESS.getValue());
            result.setNodes(context.getExecutedNodes());
            result.setVariables(context.getVariables());
            result.setResult(context.getResult());
            result.setTotalTokens(context.getTotalTokens());

            log.info("AI Flow 执行成功: 节点数={}, tokens={}", context.getExecutedNodes().size(), context.getTotalTokens());
        } else {
            // 执行失败
            result.setExecuted(ExecutionStatusEnums.ERROR.getValue());
            result.setNodes(context.getExecutedNodes());
            result.setVariables(context.getVariables());

            // 获取错误信息
            String errorMsg = response.getMessage();
            if (response.getCause() != null) {
                errorMsg = response.getCause().getMessage();
            }
            result.setError(errorMsg);
            FlowOutputSink sink = context.getOutputSink();
            if (sink != null) {
                sink.error(errorMsg, context.getFailedNodeId());
            }

            log.error("AI Flow 执行失败: error={}", errorMsg);
        }

        // 设置执行时长
        result.setDuration(System.currentTimeMillis() - startTime);

        return result;
    }

    /**
     * 构建错误结果
     */
    private AiFlowExecuteResult buildErrorResult(String errorMessage, long startTime) {
        AiFlowExecuteResult result = new AiFlowExecuteResult();
        result.setExecuted(ExecutionStatusEnums.ERROR.getValue());
        result.setError(errorMessage);
        result.setDuration(System.currentTimeMillis() - startTime);
        result.setNodes(Collections.emptyList());
        return result;
    }

}
