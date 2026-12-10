package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.NodeTypeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowDSLDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiParamDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.TemplateToken;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiEndNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiVariableAggregatorNode;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * AI Flow DSL 运行时编译器。
 */
public final class FlowCompiler {

    private static final Set<String> STREAM_CANDIDATE_TYPES = Set.of(NodeTypeConstants.LLM, NodeTypeConstants.RAG,
            NodeTypeConstants.DIFY, NodeTypeConstants.COZE, NodeTypeConstants.SUB_FLOW);

    private static final Set<String> STREAMABLE_FIELDS = Set.of("content", "result");

    private FlowCompiler() {
    }

    public static void compile(AiFlowContext ctx, AiFlowDSLDefinition dsl) {
        List<AiNodeDefinition> topNodes = dsl.getNodes();

        Map<String, AiNodeDefinition> allById = new HashMap<>();
        for (AiNodeDefinition node : topNodes) {
            collectNodeRecursive(node, allById);
        }

        List<AiNodeDefinition> endNodes = findEndNodes(allById.values());
        Set<String> midReferenced = collectMidReferencedNodeIds(allById.values());
        Set<String> loopDescendants = collectLoopDescendants(topNodes);

        Set<String> targets = new HashSet<>();
        for (AiNodeDefinition end : endNodes) {
            AiEndNode endParams = end.getEndParams();
            if (endParams == null || StrUtil.isBlank(endParams.getTemplate())) {
                throw new IllegalArgumentException("流程配置无效：End 节点缺少输出模板");
            }
            List<TemplateToken> tokens = TemplateParser.parse(endParams.getTemplate());
            endParams.setParsedTokens(tokens);
            Map<String, AiParamDefinition> endOutputParams = collectEndOutputParams(end);
            collectStreamingTargets(tokens, endOutputParams, allById, midReferenced, loopDescendants, targets);
        }
        ctx.setStreamingTargets(Collections.unmodifiableSet(targets));
    }

    private static void collectStreamingTargets(List<TemplateToken> tokens,
                                                Map<String, AiParamDefinition> endOutputParams,
                                                Map<String, AiNodeDefinition> allById,
                                                Set<String> midReferenced,
                                                Set<String> loopDescendants,
                                                Set<String> targets) {
        for (TemplateToken token : tokens) {
            if (token.isText()) {
                continue;
            }
            AiParamDefinition outputParam = endOutputParams.get(token.variableName());
            if (outputParam == null) {
                throw new IllegalArgumentException("End 模板引用的输出变量不存在: ${" + token.variableName() + "}");
            }
            // ${变量.属性} 按完成值属性读取，不参与流式直出
            if (token.hasPropertyPath()) {
                continue;
            }
            SourceRef source = parseSourceRef(outputParam.getType());
            if (source == null) {
                continue;
            }
            AiNodeDefinition node = allById.get(source.nodeId());
            if (node == null) {
                continue;
            }
            if (!canStream(node)) {
                continue;
            }
            if (!STREAMABLE_FIELDS.contains(source.field())) {
                continue;
            }
            if (midReferenced.contains(source.nodeId())) {
                continue;
            }
            if (loopDescendants.contains(source.nodeId())) {
                continue;
            }
            targets.add(source.nodeId());
        }
    }

    private static Map<String, AiParamDefinition> collectEndOutputParams(AiNodeDefinition end) {
        Map<String, AiParamDefinition> params = new HashMap<>();
        if (end.getInputParams() == null) {
            return params;
        }
        for (AiParamDefinition param : end.getInputParams()) {
            if ("content".equals(param.getName())) {
                throw new IllegalArgumentException("End 节点输出变量名 'content' 为保留键");
            }
            params.put(param.getName(), param);
        }
        return params;
    }

    private static SourceRef parseSourceRef(String value) {
        if (StrUtil.isBlank(value) || !value.contains(".")) {
            return null;
        }
        int dotIndex = value.indexOf('.');
        return new SourceRef(value.substring(0, dotIndex), value.substring(dotIndex + 1));
    }

    private static boolean canStream(AiNodeDefinition node) {
        if (!STREAM_CANDIDATE_TYPES.contains(node.getType())) {
            return false;
        }
        return !NodeTypeConstants.RAG.equals(node.getType())
                || node.getRagParams() == null
                || !YesNoEnum.YES.getCode().equals(node.getRagParams().getOnlyRecall());
    }

    private static List<AiNodeDefinition> findEndNodes(Collection<AiNodeDefinition> nodes) {
        List<AiNodeDefinition> endNodes = nodes.stream()
                .filter(node -> NodeTypeConstants.END.equals(node.getType()))
                .toList();
        if (endNodes.isEmpty()) {
            throw new IllegalArgumentException("流程配置无效：缺少 End 节点");
        }
        return endNodes;
    }

    private static void collectNodeRecursive(AiNodeDefinition node, Map<String, AiNodeDefinition> byId) {
        byId.put(node.getId(), node);
        if (NodeTypeConstants.LOOP.equals(node.getType()) && node.getLoopParams() != null) {
            List<AiNodeDefinition> children = node.getLoopParams().getChildNodes();
            if (children != null) {
                for (AiNodeDefinition child : children) {
                    collectNodeRecursive(child, byId);
                }
            }
        }
    }

    private static Set<String> collectMidReferencedNodeIds(Collection<AiNodeDefinition> nodes) {
        Set<String> result = new HashSet<>();
        for (AiNodeDefinition node : nodes) {
            if (NodeTypeConstants.VARIABLE_AGGREGATOR.equals(node.getType())
                    && node.getVariableAggregatorParams() != null
                    && node.getVariableAggregatorParams().getMappings() != null) {
                for (AiVariableAggregatorNode.Mapping mapping : node.getVariableAggregatorParams().getMappings()) {
                    if (Objects.isNull(mapping)) {
                        continue;
                    }
                    for (AiVariableAggregatorNode.Source source : mapping.resolveSources()) {
                        if (Objects.nonNull(source) && StrUtil.contains(source.getSource(), StrUtil.DOT)) {
                            result.add(StrUtil.subBefore(source.getSource(), StrUtil.DOT, false));
                        }
                    }
                }
            }
            if (NodeTypeConstants.END.equals(node.getType())) {
                continue;
            }
            if (node.getInputParams() == null) {
                continue;
            }
            for (AiParamDefinition param : node.getInputParams()) {
                String type = param.getType();
                if (type != null && type.contains(".")) {
                    result.add(type.substring(0, type.indexOf('.')));
                }
            }
        }
        return result;
    }

    private static Set<String> collectLoopDescendants(List<AiNodeDefinition> topNodes) {
        Set<String> result = new HashSet<>();
        for (AiNodeDefinition node : topNodes) {
            collectIfLoop(node, result);
        }
        return result;
    }

    private static void collectIfLoop(AiNodeDefinition node, Set<String> acc) {
        if (NodeTypeConstants.LOOP.equals(node.getType())
                && node.getLoopParams() != null
                && node.getLoopParams().getChildNodes() != null) {
            for (AiNodeDefinition child : node.getLoopParams().getChildNodes()) {
                acc.add(child.getId());
                collectIfLoop(child, acc);
            }
        }
    }

    private record SourceRef(String nodeId, String field) {
    }

}
