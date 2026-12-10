package com.shiwensoft.frame.aigc.support.mem0.dto.response;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * mem0 记忆数据项。
 *
 * @author frame
 * @date 2026/05/04
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Mem0MemoryDTO {

    /**
     * 记忆唯一标识。
     */
    @JsonProperty("id")
    private String id;

    /**
     * 记忆内容文本。
     */
    @JsonProperty("memory")
    @JsonAlias("text")
    private String memory;

    /**
     * 用户标识。
     */
    @JsonProperty("user_id")
    private String userId;

    /**
     * 代理标识。
     */
    @JsonProperty("agent_id")
    private String agentId;

    /**
     * 应用标识。
     */
    @JsonProperty("app_id")
    private String appId;

    /**
     * 运行标识。
     */
    @JsonProperty("run_id")
    private String runId;

    /**
     * 元数据。
     */
    @JsonProperty("metadata")
    private Map<String, Object> metadata;

    /**
     * 记忆分类标签。
     */
    @JsonProperty("categories")
    private List<String> categories;

    /**
     * 相似度得分。
     */
    @JsonProperty("score")
    private Double score;

    /**
     * 创建时间。
     */
    @JsonProperty("created_at")
    private String createdAt;

    /**
     * 更新时间。
     */
    @JsonProperty("updated_at")
    private String updatedAt;

}
