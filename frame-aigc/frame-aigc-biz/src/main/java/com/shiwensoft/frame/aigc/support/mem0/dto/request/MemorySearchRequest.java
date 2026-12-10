package com.shiwensoft.frame.aigc.support.mem0.dto.request;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.Map;

/**
 * mem0 记忆检索请求体。
 *
 * @author frame
 * @date 2026/05/04
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MemorySearchRequest {

    /**
     * 搜索查询文本。
     */
    @JsonProperty("query")
    private String query;

    /**
     * 过滤条件，用于限定搜索范围。
     */
    @JsonProperty("filters")
    private Map<String, Object> filters;

    /**
     * 返回结果数量。
     */
    @JsonProperty("top_k")
    private Integer topK;

    /**
     * 相似度阈值，低于此值的结果将被过滤。
     */
    @JsonProperty("threshold")
    private Double threshold;

    /**
     * 是否启用重排序。
     */
    @JsonProperty("rerank")
    private Boolean rerank;

}
