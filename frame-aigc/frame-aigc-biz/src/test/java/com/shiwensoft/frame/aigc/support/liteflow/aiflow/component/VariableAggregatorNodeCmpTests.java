package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiVariableAggregatorNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariableAggregatorNodeCmpTests {

    private final VariableAggregatorNodeCmp component = new VariableAggregatorNodeCmp();

    @Test
    void aggregatesActiveBranchesAndPreservesRealNull() {
        AiFlowContext context = context(0, 1);
        context.setVariable("left", "result", "A");
        context.setVariable("right", "result", null);

        Dict output = component.doProcess(node(), context);

        Map<?, ?> result = (Map<?, ?>) output.get(FlowConstant.RESULT);
        assertEquals(List.of("A"), result.get("leftValue"));
        assertTrue(result.containsKey("rightValue"));
        assertEquals(java.util.Collections.singletonList(null), result.get("rightValue"));
    }

    @Test
    void inactiveBranchProducesNullWithoutReadingVariable() {
        AiFlowContext context = context(0);
        context.setVariable("left", "result", "A");

        Dict output = component.doProcess(node(), context);

        Map<?, ?> result = (Map<?, ?>) output.get(FlowConstant.RESULT);
        assertEquals(List.of("A"), result.get("leftValue"));
        assertEquals(List.of(), result.get("rightValue"));
    }

    @Test
    void noActiveBranchProducesAllNullResult() {
        AiFlowContext context = context();

        Dict output = component.doProcess(node(), context);

        Map<?, ?> result = (Map<?, ?>) output.get(FlowConstant.RESULT);
        assertEquals(List.of(), result.get("leftValue"));
        assertEquals(List.of(), result.get("rightValue"));
    }

    @Test
    void activeBranchMissingVariableFails() {
        AiFlowContext context = context(0);

        FlowException exception = assertThrows(FlowException.class, () -> component.doProcess(node(), context));

        assertTrue(exception.getMessage().contains("缺少映射变量"));
    }

    @Test
    void groupedFieldPreservesAllActiveBranchesByPortOrder() {
        AiFlowContext context = context(1, 0);
        context.setVariable("left", "result", "A");
        context.setVariable("right", "result", "B");

        Dict output = component.doProcess(groupedNode(), context);

        assertEquals(List.of("A", "B"), ((Map<?, ?>) output.get(FlowConstant.RESULT)).get("answer"));
    }

    @Test
    void groupedFieldUsesTheOnlyActiveBranch() {
        AiFlowContext context = context(1);
        context.setVariable("right", "result", "B");

        Dict output = component.doProcess(groupedNode(), context);

        assertEquals(List.of("B"), ((Map<?, ?>) output.get(FlowConstant.RESULT)).get("answer"));
    }

    @Test
    void groupedFieldIsNullWhenActiveBranchHasNoSource() {
        AiFlowContext context = context(2);

        Dict output = component.doProcess(groupedNode(), context);

        Map<?, ?> result = (Map<?, ?>) output.get(FlowConstant.RESULT);
        assertTrue(result.containsKey("answer"));
        assertEquals(List.of(), result.get("answer"));
    }

    @Test
    void groupedFieldRejectsDuplicateBranch() {
        AiNodeDefinition node = groupedNode();
        node.getVariableAggregatorParams().getMappings().get(0).getSources().get(0).setBranchIndex(0);

        assertThrows(FlowException.class, () -> component.validateParams(node, context(0)));
    }

    private AiNodeDefinition groupedNode() {
        AiNodeDefinition node = new AiNodeDefinition();
        node.setId("aggregator");
        AiVariableAggregatorNode.Mapping mapping = new AiVariableAggregatorNode.Mapping();
        mapping.setName("answer");
        mapping.setSources(List.of(source(1, "right.result"), source(0, "left.result")));
        AiVariableAggregatorNode config = new AiVariableAggregatorNode();
        config.setSourceNodeId("source");
        config.setMappings(List.of(mapping));
        node.setVariableAggregatorParams(config);
        return node;
    }

    private AiVariableAggregatorNode.Source source(int branchIndex, String path) {
        AiVariableAggregatorNode.Source source = new AiVariableAggregatorNode.Source();
        source.setBranchIndex(branchIndex);
        source.setSource(path);
        return source;
    }

    private AiFlowContext context(Integer... branches) {
        AiFlowContext context = new AiFlowContext(1L, "flow");
        context.recordBranchSelections("source", List.of(branches));
        return context;
    }

    private AiNodeDefinition node() {
        AiNodeDefinition node = new AiNodeDefinition();
        node.setId("aggregator");
        AiVariableAggregatorNode config = new AiVariableAggregatorNode();
        config.setSourceNodeId("source");
        config.setMappings(List.of(mapping("leftValue", 0, "left.result"),
                mapping("rightValue", 1, "right.result")));
        node.setVariableAggregatorParams(config);
        return node;
    }

    private AiVariableAggregatorNode.Mapping mapping(String name, int branchIndex, String source) {
        AiVariableAggregatorNode.Mapping mapping = new AiVariableAggregatorNode.Mapping();
        mapping.setName(name);
        mapping.setBranchIndex(branchIndex);
        mapping.setSource(source);
        return mapping;
    }

}
