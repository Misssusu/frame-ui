package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.ContentType;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.Method;
import cn.hutool.json.JSONConfig;
import cn.hutool.json.JSONException;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiParamDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiHttpNode;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * HTTP 请求节点 LiteFlow 组件
 * <p>
 * 用于在流程中执行 HTTP 请求，支持 GET、POST、PUT、DELETE 等方法
 * 可以处理请求头、请求参数、请求体等各种 HTTP 请求组件
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.HTTP)
public class HttpNodeCmp extends AbstractAiFlowNodeComponent {

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) throws Exception {
        try {
            AiHttpNode config = validateHttpConfig(node);
            Map<String, Object> variables = prepareVariables(node, context);

            String url = FreeMarkerKit.render(config.getUrl(), variables);
            url = processUrlParameters(config, url, variables);
            Method httpMethod = Method.valueOf(config.getMethod());

            HttpRequest request = HttpRequest.of(url).method(httpMethod);
            addRequestHeaders(request, config, variables);
            addRequestBody(request, httpMethod, config, variables);

            log.info("HTTP节点[{}]开始执行: method={}, url={}", node.getId(), httpMethod, url);
            HttpResponse response = request.execute();
            log.info("HTTP节点[{}]执行完成: status={}", node.getId(), response.getStatus());

            return buildResponseResult(response);
        } catch (FlowException e) {
            throw e;
        } catch (Exception e) {
            log.error("[HTTP节点] 执行HTTP请求失败: {}", e.getMessage(), e);
            throw FlowException.nodeError(node.getId(), "[HTTP节点] -> " + e.getMessage());
        }
    }

    /**
     * 验证 HTTP 节点配置的有效性
     */
    private AiHttpNode validateHttpConfig(AiNodeDefinition node) {
        AiHttpNode config = node.getHttpParams();
        if (config == null) {
            throw FlowException.invalidParam("HTTP节点配置无效：配置对象为空");
        }
        if (config.getUrl() == null || config.getMethod() == null) {
            throw FlowException.invalidParam("HTTP节点配置无效：URL或HTTP方法未设置");
        }
        return config;
    }

    /**
     * 准备变量环境，合并输入变量、上下文变量和参数
     */
    private Map<String, Object> prepareVariables(AiNodeDefinition node, AiFlowContext context) {
        Dict inputVariables = getInputVariables(node, context);
        Map<String, Object> variables = new HashMap<>();
        variables.putAll(inputVariables);
        Map<String, Object> variableSnapshot = context.getVariablesSnapshot();
        variables.putAll(variableSnapshot);
        variables.putAll(context.getParameters());

        // 将 "nodeId.varName" 格式的 key 额外注册一份短名 "varName"，方便模板直接用 ${varName} 引用
        for (Map.Entry<String, Object> entry : variableSnapshot.entrySet()) {
            String key = entry.getKey();
            int dotIndex = key.indexOf('.');
            if (dotIndex > 0 && dotIndex < key.length() - 1) {
                variables.putIfAbsent(key.substring(dotIndex + 1), entry.getValue());
            }
        }
        return variables;
    }

    /**
     * 处理 URL 参数，将参数添加到 URL 中
     */
    private String processUrlParameters(AiHttpNode config, String url, Map<String, Object> variables) {
        List<AiParamDefinition> paramParams = config.getParamsParams();
        if (paramParams != null) {
            for (AiParamDefinition paramNode : paramParams) {
                url = addQueryParam(url, paramNode.getName(), resolveVariable(variables, paramNode.getType()));
            }
        }
        return url;
    }

    private String addQueryParam(String url, String name, String value) {
        if (StrUtil.isBlank(name) || value == null) {
            return url;
        }
        String separator = StrUtil.contains(url, "?") ? "&" : "?";
        return url + separator + URLEncoder.encode(name, StandardCharsets.UTF_8)
                + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /**
     * 设置 HTTP 请求头
     */
    private void addRequestHeaders(HttpRequest request, AiHttpNode config, Map<String, Object> variables) {
        List<AiParamDefinition> headerParams = config.getHeaderParams();
        if (headerParams != null) {
            for (AiParamDefinition paramNode : headerParams) {
                request.header(paramNode.getName(), resolveVariable(variables, paramNode.getType()));
            }
        }
    }

    /**
     * 根据 HTTP 方法添加请求体
     */
    private void addRequestBody(HttpRequest request, Method httpMethod, AiHttpNode config,
                                Map<String, Object> variables) {
        if (Method.GET.equals(httpMethod) || Method.DELETE.equals(httpMethod)) {
            return;
        }

        if (Method.POST.equals(httpMethod) || Method.PUT.equals(httpMethod)) {
            List<AiParamDefinition> bodyParams = config.getBodyParams();
            if (StrUtil.equalsAnyIgnoreCase(ContentType.FORM_URLENCODED.getValue(), config.getContentType())
                    && bodyParams != null) {
                for (AiParamDefinition paramNode : bodyParams) {
                    String value = resolveVariable(variables, paramNode.getType());
                    if (value != null) {
                        request.form(paramNode.getName(), value);
                    }
                }
            }

            String jsonBody = config.getJsonBody();
            if (StrUtil.equalsAnyIgnoreCase(ContentType.JSON.getValue(), config.getContentType())
                    && StrUtil.isNotBlank(jsonBody)) {
                request.body(FreeMarkerKit.render(jsonBody, variables));
            }
        }
    }

    /**
     * 解析变量值：先按原始 key 查找，若未命中则去掉 nodeId 前缀用短名重试
     */
    private String resolveVariable(Map<String, Object> variables, String key) {
        if (key == null) {
            return null;
        }
        String value = MapUtil.getStr(variables, key);
        if (value != null) {
            return value;
        }
        int dotIndex = key.indexOf('.');
        if (dotIndex > 0 && dotIndex < key.length() - 1) {
            return MapUtil.getStr(variables, key.substring(dotIndex + 1));
        }
        return null;
    }

    /**
     * JSON 响应体解析为对象 / 数组，便于 body.x、body[0] 访问；非 JSON 或解析失败时保留原始文本。
     */
    static Object parseBody(String body) {
        if (!JSONUtil.isTypeJSON(body)) {
            return body;
        }
        try {
            return JSONUtil.parse(body, JSONConfig.create().setIgnoreNullValue(false));
        }
        catch (JSONException e) {
            log.debug("[HTTP节点] 响应体不是合法 JSON，按文本保留: {}", e.getMessage());
            return body;
        }
    }

    private Dict buildResponseResult(HttpResponse response) {
        Map<String, Object> headers = MapUtil.newHashMap();
        response.headers().forEach((k, v) -> {
            if (k != null) {
                headers.put(k, v);
            }
        });

        String body = response.body();
        Object parsedBody = parseBody(body);
        return Dict.create()
                .set(FlowConstant.HTTP_STATUS, response.getStatus())
                .set(FlowConstant.HTTP_HEADERS, headers)
                .set(FlowConstant.HTTP_BODY, parsedBody)
                .set(FlowConstant.RESULT, parsedBody)
                .set(FlowConstant.CONTENT, body)
                .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
    }

}
