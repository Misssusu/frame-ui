package com.shiwensoft.frame.aigc.support.liteflow.aiflow;

import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.NodeTypeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowConnectionDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowDSLDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiLoopNode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiFlowChainBuilderLoopTests {

    private AiNodeDefinition node(String id, String type) {
        AiNodeDefinition node = new AiNodeDefinition();
        node.setId(id);
        node.setType(type);
        return node;
    }

    private AiNodeDefinition loopNode(String id, List<AiNodeDefinition> childNodes) {
        return loopNode(id, childNodes, 3);
    }

    private AiNodeDefinition loopNode(String id, List<AiNodeDefinition> childNodes, Integer maxIterations) {
        AiNodeDefinition node = node(id, NodeTypeConstants.LOOP);
        AiLoopNode loop = new AiLoopNode();
        loop.setMaxIterations(maxIterations);
        loop.setChildNodes(childNodes);
        node.setLoopParams(loop);
        return node;
    }

    private AiNodeDefinition loopNode(List<AiNodeDefinition> childNodes) {
        return loopNode("loop1", childNodes);
    }

    private AiFlowConnectionDefinition connection(String sourceId, String targetId) {
        AiFlowConnectionDefinition connection = new AiFlowConnectionDefinition();
        connection.setSourceId(sourceId);
        connection.setTargetId(targetId);
        return connection;
    }

    private AiFlowDSLDefinition dsl(AiNodeDefinition loopNode) {
        AiFlowDSLDefinition dsl = new AiFlowDSLDefinition();
        dsl.setNodes(List.of(node("start1", NodeTypeConstants.START), loopNode));
        dsl.setConnections(List.of(connection("start1", "loop1")));
        return dsl;
    }

    @Test
    void singleChildNodeBuildsLoopBody() {
        String el = new AiFlowChainBuilder()
                .buildELExpression(dsl(loopNode(List.of(node("text1", NodeTypeConstants.TEXT)))));

        assertEquals("THEN(aiflow_start.tag(\"start1\"), "
                + "FOR(aiflow_loop.tag(\"loop1\")).DO(THEN(aiflow_text.tag(\"text1\"))))", el);
    }

    @Test
    void missingChildNodeFails() {
        FlowException exception = assertThrows(FlowException.class,
                () -> new AiFlowChainBuilder().buildELExpression(dsl(loopNode(List.of()))));

        assertTrue(exception.getMessage().contains("未配置循环体节点"));
    }

    @Test
    void multipleChildNodesFail() {
        AiNodeDefinition loopNode = loopNode(List.of(node("text1", NodeTypeConstants.TEXT),
                node("text2", NodeTypeConstants.TEXT)));

        FlowException exception = assertThrows(FlowException.class,
                () -> new AiFlowChainBuilder().buildELExpression(dsl(loopNode)));

        assertTrue(exception.getMessage().contains("仅支持 1 个循环体节点"));
    }

    @Test
    void invalidMaxIterationsFails() {
        AiNodeDefinition loopNode = loopNode("loop1", List.of(node("text1", NodeTypeConstants.TEXT)), 0);

        FlowException exception = assertThrows(FlowException.class,
                () -> new AiFlowChainBuilder().buildELExpression(dsl(loopNode)));

        assertTrue(exception.getMessage().contains("最大循环次数必须大于 0"));
    }

    @Test
    void controlFlowChildNodeFails() {
        List<String> unsupportedTypes = List.of(NodeTypeConstants.START, NodeTypeConstants.END, NodeTypeConstants.LOOP,
                NodeTypeConstants.SWITCH, NodeTypeConstants.QUESTION);

        unsupportedTypes.forEach(type -> {
            AiNodeDefinition loopNode = loopNode(List.of(node("child_" + type, type)));
            FlowException exception = assertThrows(FlowException.class,
                    () -> new AiFlowChainBuilder().buildELExpression(dsl(loopNode)));

            assertTrue(exception.getMessage().contains("循环体节点仅支持业务节点"));
        });
    }

}
