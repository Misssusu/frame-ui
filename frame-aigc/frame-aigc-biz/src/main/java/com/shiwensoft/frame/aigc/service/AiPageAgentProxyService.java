package com.shiwensoft.frame.aigc.service;

import org.springframework.http.ResponseEntity;

/**
 * AiPageAgent 生产代理服务。
 *
 * @author frame
 * @date 2026/07/03
 */
public interface AiPageAgentProxyService {

    /**
     * 转发 OpenAI-compatible Chat Completions 请求。
     *
     * @param requestBody 原始请求体
     * @return 原始响应 JSON
     */
    ResponseEntity<String> chatCompletions(String requestBody);

}
