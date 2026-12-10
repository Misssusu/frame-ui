package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.dto.AiFlowExecuteDTO;
import com.shiwensoft.frame.aigc.entity.AiFlowEntity;
import com.shiwensoft.frame.aigc.service.AiFlowService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.ExecutionStatusEnums;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.BlockingFlowOutputSink;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.BridgeFlowOutputSink;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowDSLDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowExecuteResult;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.NodeCompletion;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiParamDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiSubFlowNode;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * 子智能体节点 LiteFlow 组件
 * <p>
 * 以阻塞模式调用其他已启用的 AI Flow，并返回子流程最终结果
 *
 * @author frame
 * @date 2026/04/21
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.SUB_FLOW)
public class SubFlowNodeCmp extends AbstractAiFlowNodeComponent {

    private final AiFlowService aiFlowService;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) throws Exception {
        try {
            AiSubFlowNode config = validateNodeConfig(node, context);
            Dict childParams = buildChildParams(config);

            AiFlowExecuteDTO childExecuteDTO = new AiFlowExecuteDTO();
            childExecuteDTO.setId(config.getFlowId());
            childExecuteDTO.setConversationId(context.getConversationId());
            if (Objects.nonNull(context.getAiFlowExecuteDTO())) {
                childExecuteDTO.setClientIp(context.getAiFlowExecuteDTO().getClientIp());
            }
            childExecuteDTO.setParams(childParams);

            Dict childEnvs = Dict.create();
            Optional.ofNullable(context.getEnvs()).ifPresent(childEnvs::putAll);
            childExecuteDTO.setEnvs(childEnvs);
            childExecuteDTO.setFlowChainIds(buildFlowChain(context));

            boolean isStreamTarget = context.getStreamingTargets().contains(node.getId());
            if (isStreamTarget) {
                BridgeFlowOutputSink bridge = new BridgeFlowOutputSink();
                context.registerStreamSource(node.getId(), bridge.asFlux());
                long startTime = System.currentTimeMillis();
                CompletableFuture.runAsync(() -> {
                    try {
                        AiFlowExecuteResult subResult = aiFlowService.executeFlowInternal(childExecuteDTO, bridge);
                        if (!ExecutionStatusEnums.SUCCESS.getValue().equals(subResult.getExecuted())) {
                            throw FlowException.nodeError(node.getId(), "[子智能体节点] -> "
                                    + StrUtil.blankToDefault(subResult.getError(), "子流程执行失败"));
                        }
                        Dict output = Dict.create()
                                .set(FlowConstant.CONTENT, extractContent(subResult.getResult()))
                                .set(FlowConstant.RESULT, subResult.getResult())
                                .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
                        context.getStreamCompletions().get(node.getId())
                                .complete(new NodeCompletion(node, toIntegerTokens(subResult.getTotalTokens()),
                                        System.currentTimeMillis() - startTime, output));
                    }
                    catch (Exception e) {
                        log.error("子智能体节点[{}]执行失败", node.getId(), e);
                        context.failStreamingNode(node.getId(), e);
                        context.getStreamCompletions().get(node.getId()).completeExceptionally(e);
                        bridge.error(e.getMessage());
                    }
                });
                return Dict.create()
                        .set(FlowConstant.CONTENT, FlowConstant.STREAM_PLACEHOLDER)
                        .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
            }

            BlockingFlowOutputSink blockingSink = new BlockingFlowOutputSink();
            AiFlowExecuteResult subResult = aiFlowService.executeFlowInternal(childExecuteDTO, blockingSink);
            if (!ExecutionStatusEnums.SUCCESS.getValue().equals(subResult.getExecuted())) {
                throw FlowException.nodeError(node.getId(), "[子智能体节点] -> " + StrUtil.blankToDefault(subResult.getError(), "子流程执行失败"));
            }

            Dict nodeResult = Dict.create()
                    .set(FlowConstant.RESULT, subResult.getResult())
                    .set(FlowConstant.CONTENT, extractContent(subResult.getResult()))
                    .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
            return nodeResult;
        } catch (FlowException e) {
            throw e;
        } catch (Exception e) {
            log.error("子智能体节点[{}]执行失败", node.getId(), e);
            throw FlowException.nodeError(node.getId(), "[子智能体节点] -> " + e.getMessage());
        }
    }

    private AiSubFlowNode validateNodeConfig(AiNodeDefinition node, AiFlowContext context) {
        AiSubFlowNode config = node.getSubFlowParams();
        if (config == null || config.getFlowId() == null) {
            throw FlowException.invalidParam("子智能体节点未选择目标流程");
        }
        if (config.getFlowId().equals(context.getFlowId())) {
            throw FlowException.invalidFlow("子智能体节点不能调用当前流程自身");
        }

        AiFlowEntity targetFlow = aiFlowService.getById(config.getFlowId());
        if (targetFlow == null) {
            throw FlowException.invalidFlow("未找到目标子流程");
        }
        if (StrUtil.isBlank(targetFlow.getDsl())) {
            throw FlowException.invalidDSL("目标子流程DSL不能为空");
        }
        validateParamMappings(config, JSONUtil.toBean(targetFlow.getDsl(), AiFlowDSLDefinition.class));
        return config;
    }

    private Dict buildChildParams(AiSubFlowNode config) {
        Dict childParams = Dict.create();
        for (AiParamDefinition mapping : Optional.ofNullable(config.getParamMappings()).orElse(List.of())) {
            if (StrUtil.isNotBlank(mapping.getName()) && StrUtil.isNotBlank(mapping.getType())) {
                childParams.set(mapping.getName(), getAiFlowContext().getVariable(mapping.getType()));
            }
        }
        return childParams;
    }

    private List<Long> buildFlowChain(AiFlowContext context) {
        List<Long> flowChainIds = new ArrayList<>(
                Optional.ofNullable(context.getAiFlowExecuteDTO())
                        .map(AiFlowExecuteDTO::getFlowChainIds)
                        .orElse(List.of())
        );
        if (!flowChainIds.contains(context.getFlowId())) {
            flowChainIds.add(context.getFlowId());
        }
        return flowChainIds;
    }

    private Integer toIntegerTokens(Long totalTokens) {
        if (totalTokens == null || totalTokens <= 0) {
            return null;
        }
        return totalTokens > Integer.MAX_VALUE ? Integer.MAX_VALUE : totalTokens.intValue();
    }

    private String extractContent(Object result) {
        if (result instanceof Map<?, ?> map) {
            Object content = map.get(FlowConstant.CONTENT);
            return content == null ? StrUtil.EMPTY : String.valueOf(content);
        }
        return result == null ? StrUtil.EMPTY : String.valueOf(result);
    }

    private void validateParamMappings(AiSubFlowNode config, AiFlowDSLDefinition dsl) {
        AiNodeDefinition startNode = findStartNode(dsl);
        if (startNode == null || startNode.getInputParams() == null || startNode.getInputParams().isEmpty()) {
            return;
        }

        List<AiParamDefinition> mappings = Optional.ofNullable(config.getParamMappings()).orElse(List.of());
        for (AiParamDefinition inputParam : startNode.getInputParams()) {
            String paramName = StrUtil.blankToDefault(inputParam.getType(), inputParam.getName());
            AiParamDefinition mapping = mappings.stream()
                    .filter(item -> StrUtil.equals(item.getName(), paramName))
                    .findFirst()
                    .orElse(null);
            if (mapping == null || StrUtil.isBlank(mapping.getType())) {
                throw FlowException.invalidParam("子流程参数映射不完整: " + paramName);
            }
        }
    }

    private AiNodeDefinition findStartNode(AiFlowDSLDefinition dsl) {
        if (dsl == null || dsl.getNodes() == null) {
            return null;
        }
        return dsl.getNodes().stream()
                .filter(node -> StrUtil.equalsIgnoreCase("start", node.getType()))
                .findFirst()
                .orElse(null);
    }

}
