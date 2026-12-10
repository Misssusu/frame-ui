package com.shiwensoft.frame.aigc.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

/**
 * Mineru Agent 轻量解析响应
 *
 * @author frame
 * @date 2026/05/12
 */
@Data
public class MineruAgentParseResponseDTO {

    /**
     * 接口状态码，成功为 0
     */
    private Integer code;

    /**
     * 接口处理信息
     */
    private String msg;

    /**
     * 请求追踪 ID
     */
    @JsonProperty("trace_id")
    private String traceId;

    /**
     * 响应数据
     */
    private AgentData data;

    @Data
    public static class AgentData {

        /**
         * 轻量解析任务 ID
         */
        @JsonProperty("task_id")
        private String taskId;

        /**
         * 文件上传地址
         */
        @JsonProperty("file_url")
        private String fileUrl;

        /**
         * 任务状态
         */
        private String state;

        /**
         * Markdown 结果地址
         */
        @JsonProperty("markdown_url")
        private String markdownUrl;

        /**
         * 错误信息
         */
        @JsonProperty("err_msg")
        private String errMsg;

    }

}
