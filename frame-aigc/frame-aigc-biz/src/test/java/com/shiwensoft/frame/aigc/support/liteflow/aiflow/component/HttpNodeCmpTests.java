package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HttpNodeCmpTests {

    @Test
    void parseBodyKeepsTextWhenJsonIsInvalid() {
        JSONObject object = assertInstanceOf(JSONObject.class, HttpNodeCmp.parseBody("{\"id\":1,\"empty\":null}"));
        assertTrue(object.containsKey("empty"));
        assertInstanceOf(JSONArray.class, HttpNodeCmp.parseBody("[1,2]"));
        assertEquals("{not json}", HttpNodeCmp.parseBody("{not json}"));
        assertEquals("plain", HttpNodeCmp.parseBody("plain"));
        assertNull(HttpNodeCmp.parseBody(null));
    }

}
