package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.VariablePathResolver;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiCodeNode;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CodeNodeCmpTests {
    @Test
    void mainReceivesNativeArraysObjectsAndScalars() throws Exception {
        AiFlowContext context = new AiFlowContext(1L, "test");
        context.setEnvs(new java.util.HashMap<>());
        context.getEnvs().put("chosen", List.of("zero", "one"));
        context.getEnvs().put("nested", Map.of("items", Arrays.asList("value", null)));
        context.getEnvs().put("empty", List.of());
        context.getEnvs().put("nil", null);
        context.getEnvs().put("count", 2);
        context.getEnvs().put("enabled", true);
        context.getEnvs().put("text", "引号\"与换行\n");
        AiNodeDefinition node = new AiNodeDefinition();
        node.setId("code");
        AiCodeNode code = new AiCodeNode();
        code.setCode("""
                function main(args) {
                  if (!Array.isArray(args.chosen) || !Array.isArray(args.nested.items)) throw 'not native arrays';
                  if (args.nested.items[1] !== null || args.nil !== null) throw 'null lost';
                  if (args.count !== 2 || args.enabled !== true || args.text.indexOf('引号') !== 0) throw 'scalar changed';
                  if (args.empty.join(' ') !== '') throw 'empty array changed';
                  return args.chosen.map(function(value) { return value.toUpperCase(); }).join(' ');
                }
                """);
        node.setCodeParams(code);
        assertEquals("ZERO ONE", new CodeNodeCmp().doProcess(node, context).getStr("result"));
    }

    @Test
    void objectReturnValueStaysAccessibleAndContentIsPrettyJson() throws Exception {
        AiFlowContext context = new AiFlowContext(1L, "test");
        context.setEnvs(new java.util.HashMap<>());
        AiNodeDefinition node = new AiNodeDefinition();
        node.setId("code");
        AiCodeNode code = new AiCodeNode();
        code.setCode("function main(args) { return { rows: [{ name: 'a' }, { name: 'b' }], empty: null }; }");
        node.setCodeParams(code);

        Dict output = new CodeNodeCmp().doProcess(node, context);

        assertEquals("b", VariablePathResolver.readPath(output.get("result"), "rows[1].name"));
        assertTrue(((Map<?, ?>) output.get("result")).containsKey("empty"));
        assertEquals("{\n  \"rows\": [\n    {\n      \"name\": \"a\"\n    },\n    {\n      \"name\": \"b\"\n    }\n  ],\n  \"empty\": null\n}",
                output.getStr("content"));
    }

    @Test
    void arrayReturnValueStaysList() throws Exception {
        AiFlowContext context = new AiFlowContext(1L, "test");
        context.setEnvs(new java.util.HashMap<>());
        AiNodeDefinition node = new AiNodeDefinition();
        node.setId("code");
        AiCodeNode code = new AiCodeNode();
        code.setCode("function main(args) { return [1, 'two']; }");
        node.setCodeParams(code);

        Object result = new CodeNodeCmp().doProcess(node, context).get("result");

        assertEquals(List.of(1, "two"), result);
    }
}
