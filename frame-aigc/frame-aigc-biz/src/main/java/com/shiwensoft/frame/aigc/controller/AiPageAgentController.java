package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.service.AiPageAgentProxyService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AiPageAgent 生产代理控制器。
 *
 * @author frame
 * @date 2026/07/03
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/page-agent/v1")
@Tag(description = "page-agent", name = "AiPageAgent 生产代理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiPageAgentController {

    private final AiPageAgentProxyService aiPageAgentProxyService;

    /**
     * OpenAI-compatible Chat Completions 代理。
     *
     * @param requestBody 原始请求体
     * @return 原始响应 JSON
     */
    @PostMapping("/chat/completions")
    public ResponseEntity<String> chatCompletions(@RequestBody String requestBody) {
        return aiPageAgentProxyService.chatCompletions(requestBody);
    }

}
