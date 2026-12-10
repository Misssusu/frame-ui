package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiVariableAggregatorNode;
import com.yomahub.liteflow.annotation.LiteflowComponent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 变量聚合节点组件。
 *
 * @author frame
 * @date 2026/08/18
 */
@LiteflowComponent(AiFlowNodeConstants.VARIABLE_AGGREGATOR)
public class VariableAggregatorNodeCmp extends AbstractAiFlowNodeComponent {

    private static final Pattern FIELD_NAME_PATTERN = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    @Override
    protected void validateParams(AiNodeDefinition node, AiFlowContext context) {
        AiVariableAggregatorNode config = node.getVariableAggregatorParams();
        if (config == null || StrUtil.isBlank(config.getSourceNodeId())) {
            throw FlowException.invalidParam("变量聚合节点未绑定来源节点");
        }
        if (CollUtil.isEmpty(config.getMappings())) {
            throw FlowException.invalidParam("变量聚合节点至少需要一个字段映射");
        }

        Set<String> names = new java.util.HashSet<>();
        for (AiVariableAggregatorNode.Mapping mapping : config.getMappings()) {
            if (mapping == null || StrUtil.isBlank(mapping.getName())
                    || !FIELD_NAME_PATTERN.matcher(mapping.getName()).matches()) {
                throw FlowException.invalidParam("变量聚合字段名必须是安全英文标识符");
            }
            if (!names.add(mapping.getName())) {
                throw FlowException.invalidParam("变量聚合字段名不能重复: " + mapping.getName());
            }
            List<AiVariableAggregatorNode.Source> sources = mapping.resolveSources();
            if (sources.isEmpty()) {
                throw FlowException.invalidParam("变量聚合字段映射不完整: " + mapping.getName());
            }
            Set<Integer> branches = new HashSet<>();
            for (AiVariableAggregatorNode.Source source : sources) {
                if (Objects.isNull(source) || Objects.isNull(source.getBranchIndex()) || source.getBranchIndex() < 0
                        || StrUtil.isBlank(source.getSource()) || !branches.add(source.getBranchIndex())) {
                    throw FlowException.invalidParam("变量聚合字段映射不完整: " + mapping.getName());
                }
            }
        }
    }

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) {
        AiVariableAggregatorNode config = node.getVariableAggregatorParams();
        Set<Integer> activeBranches = context.getBranchSelections(config.getSourceNodeId());
        Map<String, Object> result = new LinkedHashMap<>();

        for (AiVariableAggregatorNode.Mapping mapping : config.getMappings()) {
            // 激活来源按端口顺序保留全部结果，统一返回数组。
            List<AiVariableAggregatorNode.Source> active = mapping.resolveSources()
                .stream()
                .filter(source -> activeBranches.contains(source.getBranchIndex()))
                .sorted(Comparator.comparing(AiVariableAggregatorNode.Source::getBranchIndex))
                .toList();
            List<Object> values = new ArrayList<>();
            for (AiVariableAggregatorNode.Source source : active) {
                if (!context.hasStoredVariable(source.getSource())) {
                    throw FlowException.nodeError(node.getId(), "激活分支缺少映射变量: " + source.getSource());
                }
                values.add(context.getStoredVariable(source.getSource()));
            }
            result.put(mapping.getName(), values);
        }

        ensureJsonSerializable(node.getId(), result);
        return Dict.create().set(FlowConstant.RESULT, result);
    }

    private void ensureJsonSerializable(String nodeId, Map<String, Object> result) {
        try {
            JSONUtil.toJsonStr(result);
        }
        catch (Exception e) {
            throw FlowException.nodeError(nodeId, "聚合结果包含不可 JSON 序列化的值: " + e.getMessage());
        }
    }

}
