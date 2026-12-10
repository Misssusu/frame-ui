package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.json.JSONUtil;
import org.anyline.entity.DataRow;
import org.anyline.entity.DataSet;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link DbNodeCmp} 单元测试
 *
 * @author frame
 * @date 2026/07/09
 */
class DbNodeCmpTests {

    @Test
    void toPlainRowsConvertsAnylineRowsToPlainMaps() {
        DataSet<DataRow> dataSet = new DataSet<>();
        dataSet.add(new DataRow().set("id", 1).set("name", "tom"));
        dataSet.add(new DataRow().set("id", 2).set("name", "jerry"));

        List<Map<String, Object>> rows = DbNodeCmp.toPlainRows(dataSet);

        assertEquals(2, rows.size());
        assertEquals(Map.of("id", 1, "name", "tom"), rows.get(0));
        assertEquals(Map.of("id", 2, "name", "jerry"), rows.get(1));
        assertEquals("[{\"id\":1,\"name\":\"tom\"},{\"id\":2,\"name\":\"jerry\"}]", JSONUtil.toJsonStr(rows));
        assertFalse(JSONUtil.toJsonStr(rows).contains("OriginRow"));
    }

    @Test
    void toPlainRowsJsonReturnsJsonArrayString() {
        DataSet<DataRow> dataSet = new DataSet<>();
        dataSet.add(new DataRow().set("id", 1).set("name", "tom"));
        dataSet.add(new DataRow().set("id", 2).set("name", "jerry"));

        String rowsJson = DbNodeCmp.toPlainRowsJson(dataSet);

        assertEquals("[{\"id\":1,\"name\":\"tom\"},{\"id\":2,\"name\":\"jerry\"}]", rowsJson);
        assertEquals(2, JSONUtil.parseArray(rowsJson).size());
        assertFalse(rowsJson.contains("OriginRow"));
    }

    @Test
    void toPlainRowsReturnsEmptyListWhenDataSetEmpty() {
        assertTrue(DbNodeCmp.toPlainRows(new DataSet<>()).isEmpty());
        assertTrue(DbNodeCmp.toPlainRows(null).isEmpty());
        assertEquals("[]", DbNodeCmp.toPlainRowsJson(new DataSet<>()));
        assertEquals("[]", DbNodeCmp.toPlainRowsJson(null));
    }

}
