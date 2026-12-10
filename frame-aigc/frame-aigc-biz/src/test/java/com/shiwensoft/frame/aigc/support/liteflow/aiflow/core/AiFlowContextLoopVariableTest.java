package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import cn.hutool.core.lang.Dict;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.NodeTypeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowDSLDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiLoopNode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AiFlowContextLoopVariableTest {

    private AiNodeDefinition node(String id, String type) {
        AiNodeDefinition node = new AiNodeDefinition();
        node.setId(id);
        node.setType(type);
        return node;
    }

    private AiFlowContext buildContext(String iterationVarName) {
        AiNodeDefinition loopNode = node("loop1", NodeTypeConstants.LOOP);
        AiLoopNode loop = new AiLoopNode();
        loop.setMaxIterations(3);
        loop.setIterationVarName(iterationVarName);
        loop.setChildNodes(List.of(node("child1", NodeTypeConstants.TEXT)));
        loopNode.setLoopParams(loop);

        AiFlowDSLDefinition dsl = new AiFlowDSLDefinition();
        dsl.setNodes(List.of(loopNode));

        AiFlowContext ctx = new AiFlowContext(1L, "flow");
        ctx.initFromDSL(dsl);
        ctx.initLoop("loop1", 3);
        return ctx;
    }

    @Test
    void loopExecutionRecordsKeepEachIterationAndParentResults() {
        AiFlowContext ctx = buildContext("index");
        AiNodeDefinition loop = ctx.getNodeDefinition("loop1");
        loop.setOutput(Dict.create().set("results", List.of()));
        ctx.addExecutedNode(loop);
        AiNodeDefinition child = ctx.getNodeDefinition("child1");
        for (int i = 0; i < 2; i++) {
            Dict output = Dict.create().set("result", Dict.create().set("name", "loop-" + i));
            child.setStatus("success");
            child.setDuration((long) i + 1);
            child.setOutput(output);
            ctx.recordLoopResult(child.getId(), output);
            ctx.addExecutedNode(child);
        }
        assertEquals(List.of("loop-0", "loop-1"), ctx.getExecutedNodes().stream()
                .filter(record -> record.getId().equals("child1"))
                .map(record -> VariablePathResolver.readPath(record.getOutput(), "result.name")).toList());
        assertEquals(List.of(1L, 2L), ctx.getExecutedNodes().stream()
                .filter(record -> record.getId().equals("child1"))
                .map(AiNodeDefinition::getDuration).toList());
        assertEquals(List.of(Dict.create().set("name", "loop-0"), Dict.create().set("name", "loop-1")),
                ctx.getExecutedNodes().get(0).getOutput().get("results"));
    }

    @Test
    void initLoopWritesTotal() {
        AiFlowContext ctx = buildContext("index");
        assertEquals(3, ctx.getVariable("loop.total"));
    }

    @Test
    void syncLoopVariablesWritesIndexAliasAndTotal() {
        AiFlowContext ctx = buildContext("i");
        ctx.setVariable("loop", "total", -1);
        ctx.syncLoopVariables("child1", 2);
        assertEquals(2, ctx.getVariable("loop.i"));
        assertEquals(2, ctx.getVariable("loop.index"));
        assertEquals(3, ctx.getVariable("loop.total"));
    }

    @Test
    void syncLoopVariablesKeepsTotalWhenIterationVarNameConflicts() {
        AiFlowContext ctx = buildContext("total");
        ctx.setVariable("loop", "total", -1);
        ctx.syncLoopVariables("child1", 2);
        assertEquals(2, ctx.getVariable("loop.index"));
        assertEquals(3, ctx.getVariable("loop.total"));
    }

}
