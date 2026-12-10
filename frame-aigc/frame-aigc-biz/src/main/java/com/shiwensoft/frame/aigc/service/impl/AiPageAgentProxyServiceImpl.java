package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.service.AiPageAgentProxyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * AiPageAgent 生产代理服务实现。
 *
 * @author frame
 * @date 2026/07/03
 */
@Service
@RequiredArgsConstructor
public class AiPageAgentProxyServiceImpl implements AiPageAgentProxyService {

    private static final String ENABLE_THINKING = "enable_thinking";

    private final AiModelService aiModelService;

    private final RestClient.Builder restClientBuilder;

    @Override
    public ResponseEntity<String> chatCompletions(String requestBody) {
        AiModelEntity model = aiModelService.resolveRuntimeModel(StrUtil.EMPTY, ModelTypeEnums.CHAT);
        if (model == null || StrUtil.hasBlank(model.getBaseUrl(), model.getApiKey(), model.getModelName())) {
            return error(HttpStatus.BAD_REQUEST, "AiPageAgent Chat 模型配置不完整");
        }

        JSONObject payload;
        try {
            payload = JSONUtil.parseObj(requestBody);
        } catch (RuntimeException ex) {
            return error(HttpStatus.BAD_REQUEST, "AiPageAgent 请求体不是合法 JSON");
        }
        payload.set("model", model.getModelName());
        disableQwenThinking(payload, model);

        String response = restClientBuilder.clone()
                .baseUrl(model.getBaseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, String.format("Bearer %s", model.getApiKey()))
                .build()
                .post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(payload.toString())
                .retrieve()
                .body(String.class);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(response);
    }

    private static void disableQwenThinking(JSONObject payload, AiModelEntity model) {
        payload.set(ENABLE_THINKING, false);
        payload.set("thinking", JSONUtil.createObj().set("type", "disabled"));
    }

    static ResponseEntity<String> error(HttpStatus status, String message) {
        JSONObject body = JSONUtil.createObj()
                .set("error", JSONUtil.createObj()
                        .set("message", message)
                        .set("type", "invalid_request_error")
                        .set("code", status.value()));
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body.toString());
    }

}
