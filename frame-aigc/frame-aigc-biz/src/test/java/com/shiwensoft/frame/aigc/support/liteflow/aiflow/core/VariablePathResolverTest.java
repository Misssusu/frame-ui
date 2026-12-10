package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import cn.hutool.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * {@link VariablePathResolver} 单元测试
 *
 * @author frame
 * @date 2026/06/13
 */
class VariablePathResolverTest {

    @Test
    void readPathFromJsonObject() {
        JSONObject result = new JSONObject().set("a", "valueA").set("b", 2);
        assertEquals("valueA", VariablePathResolver.readPath(result, "a"));
        assertEquals(2, VariablePathResolver.readPath(result, "b"));
    }

    @Test
    void readPathNested() {
        JSONObject result = new JSONObject().set("user", new JSONObject().set("name", "tom"));
        assertEquals("tom", VariablePathResolver.readPath(result, "user.name"));
    }

    @Test
    void readPathFromPlainMap() {
        Map<String, Object> map = Map.of("a", "x");
        assertEquals("x", VariablePathResolver.readPath(map, "a"));
    }

    @Test
    void readPathFromBeanGetter() {
        assertEquals("tom", VariablePathResolver.readPath(new User(), "name"));
    }

    @Test
    void readPathMissingReturnsNull() {
        JSONObject result = new JSONObject().set("a", "x");
        assertNull(VariablePathResolver.readPath(result, "missing"));
        // 中间值不是对象时同样返回 null
        assertNull(VariablePathResolver.readPath(result, "a.b"));
    }

    @Test
    void readPathNullTargetReturnsNull() {
        assertNull(VariablePathResolver.readPath(null, "a.b"));
        assertNull(VariablePathResolver.readPath(null, null));
    }

    @Test
    void readPathBlankPathReturnsTarget() {
        JSONObject result = new JSONObject().set("a", "x");
        assertSame(result, VariablePathResolver.readPath(result, null));
        assertSame(result, VariablePathResolver.readPath(result, ""));
    }

    @Test
    void readPathSupportsListIndex() {
        Map<String, Object> result = Map.of("rows", List.of(Map.of("name", "a"), Map.of("name", "b")));
        assertEquals("b", VariablePathResolver.readPath(result, "rows[1].name"));
        assertEquals("a", VariablePathResolver.readPath(result, "rows.0.name"));
        assertEquals("b", VariablePathResolver.readPath(List.of("a", "b"), "[1]"));
        assertEquals(2, VariablePathResolver.readPath(new int[] {1, 2}, "[1]"));
        assertNull(VariablePathResolver.readPath(result, "rows[2].name"));
        assertTrue(VariablePathResolver.hasPath(result, "rows[1].name"));
        assertFalse(VariablePathResolver.hasPath(result, "rows[2]"));
    }

    public static class User {

        private final String name = "tom";

        public String getName() {
            return name;
        }

    }

}
