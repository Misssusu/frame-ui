package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.support.mem0.dto.request.MemoryAddRequest;
import com.shiwensoft.frame.aigc.support.mem0.dto.request.MemorySearchRequest;
import com.shiwensoft.frame.aigc.support.mem0.dto.response.MemorySearchResponse;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.PostExchange;

/**
 * mem0 AI 助手服务。
 * <p>
 * 基于 Spring Web Service 的声明式 HTTP 客户端，用于调用 mem0 REST API。
 *
 * @author frame
 * @date 2026/05/04
 */
public interface AiMem0AssistantService {

    /**
     * 添加记忆。
     *
     * @param request 添加请求
     */
    @PostExchange("/v3/memories/add/")
    void addMemory(@RequestBody MemoryAddRequest request);

    /**
     * 搜索记忆。
     *
     * @param request 搜索请求
     * @return 搜索响应，包含匹配的记忆列表
     */
    @PostExchange("/v3/memories/search/")
    MemorySearchResponse searchMemory(@RequestBody MemorySearchRequest request);

}
