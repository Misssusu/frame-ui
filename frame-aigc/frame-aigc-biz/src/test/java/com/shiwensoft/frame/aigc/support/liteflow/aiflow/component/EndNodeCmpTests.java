package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EndNodeCmpTests {

    @Test
    void containersRenderAsJsonCodeBlockAndScalarsStayRaw() {
        assertEquals("\n```json\n[\n  {\n    \"name\": \"a\"\n  }\n]\n```\n", EndNodeCmp.toDisplayText(List.of(Map.of("name", "a"))));
        assertEquals("tom", EndNodeCmp.toDisplayText("tom"));
        assertEquals("2", EndNodeCmp.toDisplayText(2));
        assertEquals("", EndNodeCmp.toDisplayText(null));
    }

}
