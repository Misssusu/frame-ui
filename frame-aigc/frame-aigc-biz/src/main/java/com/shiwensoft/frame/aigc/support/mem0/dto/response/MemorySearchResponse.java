package com.shiwensoft.frame.aigc.support.mem0.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

/**
 * mem0 记忆检索响应体。
 *
 * @author frame
 * @date 2026/05/04
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MemorySearchResponse {

    /**
     * 检索结果列表。
     */
    @JsonProperty("results")
    private List<Mem0MemoryDTO> results;

}
