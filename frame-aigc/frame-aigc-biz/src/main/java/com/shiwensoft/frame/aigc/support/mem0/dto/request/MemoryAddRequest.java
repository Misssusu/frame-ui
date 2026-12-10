package com.shiwensoft.frame.aigc.support.mem0.dto.request;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * mem0 记忆写入请求体。
 *
 * @author frame
 * @date 2026/05/04
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MemoryAddRequest {

    /**
     * 对话消息列表，包含用户和助手的消息。
     */
    @JsonProperty("messages")
    private List<Message> messages;

    /**
     * 用户标识，用于隔离不同用户的记忆。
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
     * 元数据，用于存储额外的上下文信息。
     */
    @JsonProperty("metadata")
    private Map<String, Object> metadata;

    /**
     * 自定义指令，用于指导记忆提取。
     */
    @JsonProperty("custom_instructions")
    private String customInstructions;

    /**
     * 是否启用推理模式。
     */
    @JsonProperty("infer")
    private Boolean infer;

    /**
     * 对话消息。
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Message {

        /**
         * 角色，如 "user" 或 "assistant"。
         */
        @JsonProperty("role")
        private String role;

        /**
         * 消息内容。
         */
        @JsonProperty("content")
        private String content;

    }

}
