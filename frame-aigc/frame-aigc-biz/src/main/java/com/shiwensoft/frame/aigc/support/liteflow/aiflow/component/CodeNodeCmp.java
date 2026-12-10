package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSON;
import cn.hutool.json.JSONUtil;
import cn.hutool.json.JSONConfig;
import cn.hutool.script.JavaScriptEngine;
import cn.hutool.script.ScriptUtil;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiCodeNode;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.extern.slf4j.Slf4j;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;

/**
 * 代码执行节点 LiteFlow 组件
 * <p>
 * 用于执行 JavaScript 代码的节点处理器
 * 支持在代码中使用模板变量，并执行 main 函数
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@LiteflowComponent(AiFlowNodeConstants.CODE)
public class CodeNodeCmp extends AbstractAiFlowNodeComponent {

    /**
     * JavaScript 引擎，用于执行用户编写的 JavaScript 代码
     */
    private static final JavaScriptEngine JAVASCRIPT_ENGINE = ScriptUtil.getJavaScriptEngine();

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) throws Exception {
        try {
            // 节点配置验证
            AiCodeNode config = node.getCodeParams();
            if (config == null || config.getCode() == null) {
                throw FlowException.invalidParam("代码节点配置无效");
            }

            // 获取输入参数
            Dict variables = getInputVariables(node, context);

            // 增加环境变量参数，使代码可以访问环境变量
            variables.putAll(context.getEnvs());

            // 使用模板引擎替换代码中的变量占位符
            String script = FreeMarkerKit.render(config.getCode(), variables);

            log.info("代码节点[{}]开始执行 JavaScript 脚本", node.getId());

            // 用 JSON 数据边界将 Java 集合/对象转为原生 JS 数组/对象，保留 null。
            // JSON 文本作为方法参数传递，不拼接到可执行脚本中。
            Object arguments = JAVASCRIPT_ENGINE.invokeMethod(JAVASCRIPT_ENGINE.eval("JSON"), "parse",
                    JSONUtil.toJsonStr(variables, JSONConfig.create().setIgnoreNullValue(false)));

            // 执行 JavaScript 代码
            JAVASCRIPT_ENGINE.eval(script);

            // 调用代码中的 main 函数并获取返回值
            Object returnValue = JAVASCRIPT_ENGINE.invokeFunction("main", arguments);
            Object result = toNativeValue(returnValue);

            log.info("代码节点[{}]执行成功: result={}", node.getId(), result);

            return Dict.create()
                    .set(FlowConstant.CONTENT, result instanceof JSON ? FreeMarkerKit.toJson(result, true) : result.toString())
                    .set(FlowConstant.RESULT, result)
                    .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());

        } catch (FlowException e) {
            throw e;
        } catch (Exception e) {
            log.error("代码节点[{}]执行失败", node.getId(), e);
            throw FlowException.nodeError(node.getId(), "[代码节点] -> " + e.getMessage());
        }
    }

    /**
     * 将 JavaScript 返回值转换为可路径访问的 Java 值
     * 对象/数组经 JS JSON.stringify 转为 JSONObject / JSONArray（Nashorn 的数组也表现为 Map），标量原样返回
     */
    private Object toNativeValue(Object value) throws Exception {
        if (Objects.isNull(value)) {
            return StrUtil.EMPTY;
        }
        if (value instanceof Map || value instanceof Collection) {
            Object json = JAVASCRIPT_ENGINE.invokeMethod(JAVASCRIPT_ENGINE.eval("JSON"), "stringify", value);
            return JSONUtil.parse(json, JSONConfig.create().setIgnoreNullValue(false));
        }
        return value;
    }

}
