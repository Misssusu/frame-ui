package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.service.AiDatasourceService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiDbNode;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.util.R;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.anyline.entity.DataRow;
import org.anyline.entity.DataSet;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据库节点 LiteFlow 组件
 * <p>
 * 用于执行 SQL 查询的节点处理器
 * 支持使用模板变量动态构建 SQL 语句
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.DB)
public class DbNodeCmp extends AbstractAiFlowNodeComponent {

    /**
     * 数据源服务，用于执行 SQL 查询
     */
    private final AiDatasourceService datasourceService;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) throws Exception {
        try {
            // 节点配置验证
            AiDbNode config = node.getDbParams();
            if (config == null || config.getSql() == null) {
                throw FlowException.invalidParam("数据库节点配置无效");
            }

            // 获取输入参数
            Dict variables = getInputVariables(node, context);

            // 使用模板引擎替换 SQL 中的变量占位符
            String sql = FreeMarkerKit.render(config.getSql(), variables);

            log.info("数据库节点[{}]开始执行: dbId={}, sql={}", node.getId(), config.getDbId(), sql);

            // 调用数据源服务执行 SQL 查询
            R<DataSet> execSQLResult = datasourceService.executeQuery(config.getDbId(), sql);


            if (execSQLResult.isOk()) {
                log.info("数据库节点[{}]执行成功", node.getId());
                String markdownTable = PromptBuilder.toMarkdownTable(execSQLResult.getData());
                List<Map<String, Object>> rows = toPlainRows(execSQLResult.getData());

                return Dict.create()
                        .set(FlowConstant.RESULT, rows)
                        .set(FlowConstant.CONTENT, markdownTable)
                        .set(FlowConstant.SQL, sql)
                        .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
            } else {
                throw new RuntimeException("SQL执行失败: " + execSQLResult.getMsg());
            }

        } catch (FlowException e) {
            throw e;
        } catch (Exception e) {
            log.error("数据库节点[{}]执行失败", node.getId(), e);
            throw FlowException.nodeError(node.getId(), "[数据库节点] -> " + e.getMessage());
        }
    }

    static List<Map<String, Object>> toPlainRows(DataSet dataSet) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (dataSet == null || dataSet.isEmpty() || dataSet.getRows() == null) {
            return rows;
        }

        for (Object rowObject : dataSet.getRows()) {
            if (!(rowObject instanceof DataRow row)) {
                continue;
            }
            Map<String, Object> plainRow = new LinkedHashMap<>();
            for (String key : row.keys()) {
                plainRow.put(key, row.get(key));
            }
            rows.add(plainRow);
        }
        return rows;
    }

    static String toPlainRowsJson(DataSet dataSet) {
        return JSONUtil.toJsonStr(toPlainRows(dataSet));
    }

}
