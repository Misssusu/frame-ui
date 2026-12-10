package com.shiwensoft.frame.aigc.support.util;

import cn.hutool.core.lang.Dict;
import cn.hutool.json.JSONObject;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link FreeMarkerKit} JSON 对象属性渲染测试
 *
 * @author frame
 * @date 2026/06/13
 */
class FreeMarkerKitTest {

    @Test
    void renderJsonObjectProperty() {
        JSONObject info = new JSONObject().set("a", "张三").set("b", 5);
        String out = FreeMarkerKit.render("名称：${info.a}，数量：${info.b}", Dict.create().set("info", info));
        assertEquals("名称：张三，数量：5", out);
    }

    @Test
    void renderPlainVariableKeepsLegacyBehavior() {
        String out = FreeMarkerKit.render("${arg1}", Dict.create().set("arg1", "hello"));
        assertEquals("hello", out);
    }

    @Test
    void rendersContainersAsTextWithoutLosingTemplateOperations() {
        Dict model = Dict.create().set("chosen", List.of("zero", "one"))
                .set("info", Map.of("name", "demo"))
                .set("empty", List.of()).set("array", new int[] {1, 2});
        assertEquals("[\"zero\",\"one\"]|{\"name\":\"demo\"}|[]|[1,2]|zero one|demo|2|zeroone|one",
                FreeMarkerKit.render("${chosen}|${info}|${empty}|${array}|${chosen?join(' ')}|${info.name}|${chosen?size}|<#list chosen as item>${item}</#list>|${chosen[1]}", model));
    }

    @Test
    void rendersScalarsWithoutLocaleFormattingOrBooleanError() {
        Dict model = Dict.create().set("id", 1793360747654L).set("ratio", 0.123456).set("flag", true);
        assertEquals("1793360747654|0.123456|true", FreeMarkerKit.render("${id}|${ratio}|${flag}", model));
    }

}
