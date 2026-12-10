package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.NodeTypeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowDSLDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiParamDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiEndNode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FlowCompiler} 流式目标编译测试
 *
 * @author frame
 * @date 2026/06/13
 */
class FlowCompilerTest {

    private AiNodeDefinition llmNode(String id) {
        AiNodeDefinition node = new AiNodeDefinition();
        node.setId(id);
        node.setType(NodeTypeConstants.LLM);
        return node;
    }

    private AiNodeDefinition endNode(String template, AiParamDefinition... params) {
        AiNodeDefinition node = new AiNodeDefinition();
        node.setId("end1");
        node.setType(NodeTypeConstants.END);
        AiEndNode endParams = new AiEndNode();
        endParams.setTemplate(template);
        node.setEndParams(endParams);
        node.setInputParams(List.of(params));
        return node;
    }

    private AiParamDefinition param(String name, String type) {
        AiParamDefinition p = new AiParamDefinition();
        p.setName(name);
        p.setType(type);
        return p;
    }

    private AiFlowContext compile(AiNodeDefinition... nodes) {
        AiFlowDSLDefinition dsl = new AiFlowDSLDefinition();
        dsl.setNodes(List.of(nodes));
        AiFlowContext ctx = new AiFlowContext(1L, "flow");
        FlowCompiler.compile(ctx, dsl);
        return ctx;
    }

    @Test
    void plainContentRefIsStreamingTarget() {
        AiFlowContext ctx = compile(llmNode("llm1"), endNode("${answer}", param("answer", "llm1.content")));
        assertTrue(ctx.getStreamingTargets().contains("llm1"));
    }

    @Test
    void propertyPathRefIsNotStreamingTarget() {
        // info <- llm1.result 且模板写 ${info.a}：属性访问按完成值读取，不进入流式目标
        AiFlowContext ctx = compile(llmNode("llm1"), endNode("${info.a}", param("info", "llm1.result")));
        assertTrue(ctx.getStreamingTargets().isEmpty());
    }

    @Test
    void mixedRefsOfSameVariablePlainOneStillStreams() {
        // ${answer} 纯引用 + ${answer.x} 属性引用共存：属性引用被跳过，不影响纯引用进入流式目标
        AiFlowContext ctx = compile(llmNode("llm1"),
                endNode("${answer} ${answer.x}", param("answer", "llm1.content")));
        assertTrue(ctx.getStreamingTargets().contains("llm1"));
    }

    @Test
    void propertyPathRefStillValidatesRootVariable() {
        // 注意：根变量缺失校验先于 hasPropertyPath 跳过执行，顺序不可颠倒
        assertThrows(IllegalArgumentException.class,
                () -> compile(llmNode("llm1"), endNode("${missing.a}", param("info", "llm1.result"))));
    }

}
