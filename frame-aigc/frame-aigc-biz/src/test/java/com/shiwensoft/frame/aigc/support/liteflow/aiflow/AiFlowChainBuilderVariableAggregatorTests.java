package com.shiwensoft.frame.aigc.support.liteflow.aiflow;

import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.NodeTypeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowConnectionDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowDSLDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiParamDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiQuestionNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiSwitchNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiVariableAggregatorNode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiFlowChainBuilderVariableAggregatorTests {

    @Test
    void switchBranchesJoinBeforeCommonSuffix() {
        AiNodeDefinition aggregator = aggregator("agg", "switch", List.of(
                mapping("left", 0, "text0.result"), mapping("right", 1, "text1.result")));
        AiFlowDSLDefinition dsl = dsl(
                List.of(node("start", NodeTypeConstants.START), switchNode("switch"), outputNode("text0"),
                        outputNode("text1"), aggregator, node("end", NodeTypeConstants.END)),
                List.of(connection("start", "switch"), connection("switch", "text0", 0),
                        connection("switch", "text1", 1), connection("text0", "agg"),
                        connection("text1", "agg"), connection("agg", "end")));

        String el = new AiFlowChainBuilder().buildELExpression(dsl);

        assertEquals("THEN(aiflow_start.tag(\"start\"), aiflow_switch.tag(\"switch\"), "
                + "WHEN(CATCH(THEN(aiflow_parallel_branch_lifecycle.tag(\"start:switch:0:2:true\"), "
                + "IF(aiflow_switch_guard.tag(\"switch:0\"), THEN(aiflow_text.tag(\"text0\"))), "
                + "aiflow_parallel_branch_lifecycle.tag(\"await:switch:0:2:true\"))).DO("
                + "aiflow_parallel_branch_lifecycle.tag(\"fail:switch:0:2:true\")), "
                + "CATCH(THEN(aiflow_parallel_branch_lifecycle.tag(\"start:switch:1:2:true\"), "
                + "IF(aiflow_switch_guard.tag(\"switch:1\"), THEN(aiflow_text.tag(\"text1\"))), "
                + "aiflow_parallel_branch_lifecycle.tag(\"await:switch:1:2:true\"))).DO("
                + "aiflow_parallel_branch_lifecycle.tag(\"fail:switch:1:2:true\"))), "
                + "aiflow_variableaggregator.tag(\"agg\"), aiflow_end.tag(\"end\"))", el);
    }

    @Test
    void questionBranchesJoinBeforeCommonSuffix() {
        AiNodeDefinition aggregator = aggregator("agg", "question", List.of(
                mapping("left", 0, "text0.result"), mapping("right", 1, "text1.result")));
        AiFlowDSLDefinition dsl = dsl(
                List.of(node("start", NodeTypeConstants.START), questionNode("question"), outputNode("text0"),
                        outputNode("text1"), aggregator, node("end", NodeTypeConstants.END)),
                List.of(connection("start", "question"), connection("question", "text0", 0),
                        connection("question", "text1", 1), connection("text0", "agg"),
                        connection("text1", "agg"), connection("agg", "end")));

        String el = new AiFlowChainBuilder().buildELExpression(dsl);

        assertEquals("THEN(aiflow_start.tag(\"start\"), SWITCH(aiflow_question.tag(\"question\")).TO("
                + "THEN(aiflow_text.tag(\"text0\")).id(\"branch_0\"), "
                + "THEN(aiflow_text.tag(\"text1\")).id(\"branch_1\")), "
                + "aiflow_variableaggregator.tag(\"agg\"), aiflow_end.tag(\"end\"))", el);
    }

    @Test
    void directBranchUsesArrivalPlaceholder() {
        AiNodeDefinition aggregator = aggregator("agg", "switch", List.of(mapping("right", 1, "text1.result")));
        AiFlowDSLDefinition dsl = dsl(
                List.of(node("start", NodeTypeConstants.START), switchNode("switch"), outputNode("text1"),
                        aggregator, node("end", NodeTypeConstants.END)),
                List.of(connection("start", "switch"), connection("switch", "agg", 0),
                        connection("switch", "text1", 1), connection("text1", "agg"), connection("agg", "end")));

        String el = new AiFlowChainBuilder().buildELExpression(dsl);

        assertTrue(el.contains("THEN(aiflow_branch_arrival.tag(\"switch:0\"))"));
        assertEquals(1, countOccurrences(el, "aiflow_variableaggregator.tag(\"agg\")"));
    }

    @Test
    void rejectsNodeSharedBeforeAggregator() {
        AiNodeDefinition aggregator = aggregator("agg", "switch", List.of(
                mapping("left", 0, "text0.result"), mapping("right", 1, "text1.result")));
        AiFlowDSLDefinition dsl = dsl(
                List.of(node("start", NodeTypeConstants.START), switchNode("switch"), outputNode("text0"),
                        outputNode("text1"), outputNode("common"), aggregator, node("end", NodeTypeConstants.END)),
                List.of(connection("start", "switch"), connection("switch", "text0", 0),
                        connection("switch", "text1", 1), connection("text0", "common"),
                        connection("text1", "common"), connection("common", "agg"), connection("agg", "end")));

        FlowException exception = assertThrows(FlowException.class,
                () -> new AiFlowChainBuilder().buildELExpression(dsl));

        assertTrue(exception.getMessage().contains("首次共享"));
    }

    @Test
    void rejectsMappingFromAnotherBranch() {
        AiNodeDefinition aggregator = aggregator("agg", "switch", List.of(mapping("left", 0, "text1.result")));
        AiFlowDSLDefinition dsl = dsl(
                List.of(node("start", NodeTypeConstants.START), switchNode("switch"), outputNode("text0"),
                        outputNode("text1"), aggregator, node("end", NodeTypeConstants.END)),
                List.of(connection("start", "switch"), connection("switch", "text0", 0),
                        connection("switch", "text1", 1), connection("text0", "agg"),
                        connection("text1", "agg"), connection("agg", "end")));

        FlowException exception = assertThrows(FlowException.class,
                () -> new AiFlowChainBuilder().buildELExpression(dsl));

        assertTrue(exception.getMessage().contains("所属分支内"));
    }

    @Test
    void rejectsMappingFromAggregatorItself() {
        AiNodeDefinition aggregator = aggregator("agg", "switch", List.of(mapping("self", 0, "agg.result")));
        AiFlowDSLDefinition dsl = dsl(
                List.of(node("start", NodeTypeConstants.START), switchNode("switch"), outputNode("text0"),
                        outputNode("text1"), aggregator, node("end", NodeTypeConstants.END)),
                List.of(connection("start", "switch"), connection("switch", "text0", 0),
                        connection("switch", "text1", 1), connection("text0", "agg"),
                        connection("text1", "agg"), connection("agg", "end")));

        FlowException exception = assertThrows(FlowException.class,
                () -> new AiFlowChainBuilder().buildELExpression(dsl));

        assertTrue(exception.getMessage().contains("不能引用自身结果"));
    }

    @Test
    void rejectsMappingFromClosedNestedBranch() {
        AiNodeDefinition innerAggregator = aggregator("innerAgg", "innerSwitch", List.of(
                mapping("left", 0, "inner0.result"), mapping("right", 1, "inner1.result")));
        AiNodeDefinition outerAggregator = aggregator("outerAgg", "outerSwitch",
                List.of(mapping("leaked", 0, "inner0.result")));
        AiFlowDSLDefinition dsl = dsl(
                List.of(node("start", NodeTypeConstants.START), switchNode("outerSwitch"),
                        switchNode("innerSwitch"), outputNode("inner0"), outputNode("inner1"), innerAggregator,
                        outputNode("outer1"), outerAggregator, node("end", NodeTypeConstants.END)),
                List.of(connection("start", "outerSwitch"), connection("outerSwitch", "innerSwitch", 0),
                        connection("outerSwitch", "outer1", 1), connection("innerSwitch", "inner0", 0),
                        connection("innerSwitch", "inner1", 1), connection("inner0", "innerAgg"),
                        connection("inner1", "innerAgg"), connection("innerAgg", "outerAgg"),
                        connection("outer1", "outerAgg"), connection("outerAgg", "end")));

        FlowException exception = assertThrows(FlowException.class,
                () -> new AiFlowChainBuilder().buildELExpression(dsl));

        assertTrue(exception.getMessage().contains("所属分支内"));
    }

    @Test
    void nestedSwitchUsesSafeParentCancellationBoundary() {
        AiNodeDefinition innerAggregator = aggregator("innerAgg", "innerSwitch", List.of(
                mapping("left", 0, "inner0.result"), mapping("right", 1, "inner1.result")));
        AiNodeDefinition outerAggregator = aggregator("outerAgg", "outerSwitch", List.of(
                mapping("nested", 0, "innerAgg.result"), mapping("right", 1, "outer1.result")));
        AiFlowDSLDefinition dsl = dsl(
                List.of(node("start", NodeTypeConstants.START), switchNode("outerSwitch"),
                        switchNode("innerSwitch"), outputNode("inner0"), outputNode("inner1"), innerAggregator,
                        outputNode("outer1"), outerAggregator, node("end", NodeTypeConstants.END)),
                List.of(connection("start", "outerSwitch"), connection("outerSwitch", "innerSwitch", 0),
                        connection("outerSwitch", "outer1", 1), connection("innerSwitch", "inner0", 0),
                        connection("innerSwitch", "inner1", 1), connection("inner0", "innerAgg"),
                        connection("inner1", "innerAgg"), connection("innerAgg", "outerAgg"),
                        connection("outer1", "outerAgg"), connection("outerAgg", "end")));

        String el = new AiFlowChainBuilder().buildELExpression(dsl);

        assertTrue(el.contains("start:outerSwitch:0:2:false"));
        assertTrue(el.contains("start:innerSwitch:0:2:true"));
        assertEquals(1, countOccurrences(el, "aiflow_variableaggregator.tag(\"innerAgg\")"));
        assertEquals(1, countOccurrences(el, "aiflow_variableaggregator.tag(\"outerAgg\")"));
    }

    @Test
    void rejectsDeadEndAfterAggregator() {
        AiNodeDefinition aggregator = aggregator("agg", "switch", List.of(
                mapping("left", 0, "text0.result"), mapping("right", 1, "text1.result")));
        AiFlowDSLDefinition dsl = dsl(
                List.of(node("start", NodeTypeConstants.START), switchNode("switch"), outputNode("text0"),
                        outputNode("text1"), aggregator, switchNode("postSwitch"), outputNode("dead"),
                        node("end", NodeTypeConstants.END)),
                List.of(connection("start", "switch"), connection("switch", "text0", 0),
                        connection("switch", "text1", 1), connection("text0", "agg"),
                        connection("text1", "agg"), connection("agg", "postSwitch"),
                        connection("postSwitch", "end", 0), connection("postSwitch", "dead", 1)));

        FlowException exception = assertThrows(FlowException.class,
                () -> new AiFlowChainBuilder().buildELExpression(dsl));

        assertTrue(exception.getMessage().contains("未到达结束节点"));
    }

    @Test
    void rejectsDifferentEndNodesAfterAggregator() {
        AiNodeDefinition aggregator = aggregator("agg", "switch", List.of(
                mapping("left", 0, "text0.result"), mapping("right", 1, "text1.result")));
        AiFlowDSLDefinition dsl = dsl(
                List.of(node("start", NodeTypeConstants.START), switchNode("switch"), outputNode("text0"),
                        outputNode("text1"), aggregator, switchNode("postSwitch"),
                        node("end0", NodeTypeConstants.END), node("end1", NodeTypeConstants.END)),
                List.of(connection("start", "switch"), connection("switch", "text0", 0),
                        connection("switch", "text1", 1), connection("text0", "agg"),
                        connection("text1", "agg"), connection("agg", "postSwitch"),
                        connection("postSwitch", "end0", 0), connection("postSwitch", "end1", 1)));

        FlowException exception = assertThrows(FlowException.class,
                () -> new AiFlowChainBuilder().buildELExpression(dsl));

        assertTrue(exception.getMessage().contains("只能到达一个结束节点"));
    }

    private int countOccurrences(String value, String part) {
        return (value.length() - value.replace(part, "").length()) / part.length();
    }

    private AiFlowDSLDefinition dsl(List<AiNodeDefinition> nodes, List<AiFlowConnectionDefinition> connections) {
        AiFlowDSLDefinition dsl = new AiFlowDSLDefinition();
        dsl.setNodes(nodes);
        dsl.setConnections(connections);
        return dsl;
    }

    private AiNodeDefinition node(String id, String type) {
        AiNodeDefinition node = new AiNodeDefinition();
        node.setId(id);
        node.setType(type);
        return node;
    }

    private AiNodeDefinition outputNode(String id) {
        AiNodeDefinition node = node(id, NodeTypeConstants.TEXT);
        node.setOutputParams(List.of(param("result", "String")));
        return node;
    }

    private AiNodeDefinition switchNode(String id) {
        AiNodeDefinition node = node(id, NodeTypeConstants.SWITCH);
        AiSwitchNode config = new AiSwitchNode();
        config.setCases(List.of(switchCase("0"), switchCase("1")));
        node.setSwitchParams(config);
        return node;
    }

    private AiSwitchNode.Case switchCase(String value) {
        AiSwitchNode.Case item = new AiSwitchNode.Case();
        item.setName(value);
        item.setValue(value);
        return item;
    }

    private AiNodeDefinition questionNode(String id) {
        AiNodeDefinition node = node(id, NodeTypeConstants.QUESTION);
        AiQuestionNode config = new AiQuestionNode();
        List<AiQuestionNode.Category> categories = new ArrayList<>();
        for (String value : List.of("0", "1")) {
            AiQuestionNode.Category category = new AiQuestionNode.Category();
            category.setName(value);
            category.setValue(value);
            categories.add(category);
        }
        config.setCategories(categories);
        node.setQuestionParams(config);
        return node;
    }

    private AiNodeDefinition aggregator(String id, String sourceNodeId,
                                        List<AiVariableAggregatorNode.Mapping> mappings) {
        AiNodeDefinition node = node(id, NodeTypeConstants.VARIABLE_AGGREGATOR);
        AiVariableAggregatorNode config = new AiVariableAggregatorNode();
        config.setSourceNodeId(sourceNodeId);
        config.setMappings(mappings);
        node.setVariableAggregatorParams(config);
        node.setOutputParams(List.of(param("result", "Object")));
        return node;
    }

    private AiVariableAggregatorNode.Mapping mapping(String name, int branchIndex, String source) {
        AiVariableAggregatorNode.Mapping mapping = new AiVariableAggregatorNode.Mapping();
        mapping.setName(name);
        mapping.setBranchIndex(branchIndex);
        mapping.setSource(source);
        return mapping;
    }

    private AiParamDefinition param(String name, String type) {
        AiParamDefinition param = new AiParamDefinition();
        param.setName(name);
        param.setType(type);
        return param;
    }

    private AiFlowConnectionDefinition connection(String sourceId, String targetId) {
        return connection(sourceId, targetId, null);
    }

    private AiFlowConnectionDefinition connection(String sourceId, String targetId, Integer portIndex) {
        AiFlowConnectionDefinition connection = new AiFlowConnectionDefinition();
        connection.setSourceId(sourceId);
        connection.setTargetId(targetId);
        connection.setPortIndex(portIndex);
        return connection;
    }

}
