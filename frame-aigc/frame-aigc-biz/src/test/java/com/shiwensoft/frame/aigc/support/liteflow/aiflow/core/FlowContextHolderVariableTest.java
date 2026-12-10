package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import cn.hutool.core.lang.Dict;
import cn.hutool.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FlowContextHolder#getVariable(String)} 点路径解析测试
 *
 * @author frame
 * @date 2026/06/13
 */
class FlowContextHolderVariableTest {

    private FlowContextHolder buildContext() {
        FlowContextHolder ctx = new FlowContextHolder(1L, "flow");
        ctx.setEnvs(new HashMap<>());
        JSONObject result = new JSONObject().set("a", "valueA").set("b", 2);
        ctx.setVariables("node1", Dict.create().set("result", result).set("content", result.toStringPretty()));
        return ctx;
    }

    @Test
    void getVariableWholeObject() {
        FlowContextHolder ctx = buildContext();
        Object value = ctx.getVariable("node1.result");
        assertSame(JSONObject.class, value.getClass());
        assertEquals("valueA", ((JSONObject) value).getStr("a"));
    }

    @Test
    void getVariableObjectProperty() {
        FlowContextHolder ctx = buildContext();
        assertEquals("valueA", ctx.getVariable("node1.result.a"));
        assertEquals(2, ctx.getVariable("node1.result.b"));
    }

    @Test
    void getVariableListIndexPath() {
        FlowContextHolder ctx = buildContext();
        ctx.setVariable("db", "result", List.of(Map.of("name", "tom")));
        assertEquals("tom", ctx.getVariable("db.result[0].name"));
        assertTrue(ctx.hasStoredVariable("db.result[0].name"));
        assertNull(ctx.getStoredVariable("db.result[1].name"));
    }

    @Test
    void getVariableMissingPropertyReturnsNull() {
        FlowContextHolder ctx = buildContext();
        assertNull(ctx.getVariable("node1.result.missing"));
    }

    @Test
    void getVariableLiteralWithoutDotKeepsLegacyBehavior() {
        FlowContextHolder ctx = buildContext();
        // 用户手填固定值场景：无点号且未命中时返回 key 本身
        assertEquals("hello", ctx.getVariable("hello"));
    }

    @Test
    void getVariableSingleDotKeepsLegacyBehavior() {
        FlowContextHolder ctx = buildContext();
        assertEquals(((JSONObject) ctx.getVariable("node1.result")).toStringPretty(),
                ctx.getVariable("node1.content"));
    }

    @Test
    void parametersStillAcceptNullValues() {
        FlowContextHolder ctx = buildContext();
        ctx.setParameter("optional", null);
        assertNull(ctx.getParameter("optional"));
    }

}
