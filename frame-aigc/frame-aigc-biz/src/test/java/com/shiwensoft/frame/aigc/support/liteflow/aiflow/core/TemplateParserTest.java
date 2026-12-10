package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.TemplateToken;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link TemplateParser} End 模板解析测试
 *
 * @author frame
 * @date 2026/06/13
 */
class TemplateParserTest {

    @Test
    void parsePlainVariable() {
        List<TemplateToken> tokens = TemplateParser.parse("${info}");
        assertEquals(1, tokens.size());
        assertFalse(tokens.get(0).isText());
        assertEquals("info", tokens.get(0).variableName());
        assertNull(tokens.get(0).propertyPath());
        assertFalse(tokens.get(0).hasPropertyPath());
    }

    @Test
    void parsePropertyPathVariable() {
        List<TemplateToken> tokens = TemplateParser.parse("名称：${info.a}");
        assertEquals(2, tokens.size());
        assertTrue(tokens.get(0).isText());
        assertEquals("名称：", tokens.get(0).text());
        assertEquals("info", tokens.get(1).variableName());
        assertEquals("a", tokens.get(1).propertyPath());
        assertTrue(tokens.get(1).hasPropertyPath());
    }

    @Test
    void parseDeepPropertyPath() {
        List<TemplateToken> tokens = TemplateParser.parse("${info.a.b}");
        assertEquals(1, tokens.size());
        assertEquals("info", tokens.get(0).variableName());
        assertEquals("a.b", tokens.get(0).propertyPath());
    }

    @Test
    void parseMixedTemplate() {
        List<TemplateToken> tokens = TemplateParser.parse("x${a}y${b.c}z");
        assertEquals(5, tokens.size());
        assertEquals("a", tokens.get(1).variableName());
        assertNull(tokens.get(1).propertyPath());
        assertEquals("b", tokens.get(3).variableName());
        assertEquals("c", tokens.get(3).propertyPath());
        assertEquals("z", tokens.get(4).text());
    }

    @Test
    void parseIndexPropertyPath() {
        List<TemplateToken> tokens = TemplateParser.parse("${rows[0].name}|${rows[1]}");
        assertEquals("rows", tokens.get(0).variableName());
        assertEquals("[0].name", tokens.get(0).propertyPath());
        assertEquals("[1]", tokens.get(2).propertyPath());
    }

}
