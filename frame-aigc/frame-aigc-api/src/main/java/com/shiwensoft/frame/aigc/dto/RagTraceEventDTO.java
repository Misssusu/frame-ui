package com.shiwensoft.frame.aigc.dto;

import lombok.Builder;
import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * RAG 执行链路的单个实时溯源事件。
 * <p>
 * 事件仅用于本次流式聊天的 SSE 输出，不作为聊天消息持久化。
 * </p>
 */
@Data
@Builder
public class RagTraceEventDTO {

    /** 事件协议版本。 */
    private Integer version;

    /** 单次 RAG 执行的溯源标识。 */
    private String traceId;

    /** 单调递增序号。 */
    private Long sequence;

    /** 阶段编码。 */
    private String stage;

    /** STARTED / COMPLETED / FAILED。 */
    private String status;

    /** 事件发生时间，Unix 毫秒。 */
    private Long timestamp;

    /** 阶段耗时，完成或失败时返回。 */
    private Long durationMs;

    /** 阶段结构化数据。 */
    @Builder.Default
    private Map<String, Object> data = new LinkedHashMap<>();

    /** 脱敏后的错误信息。 */
    private ErrorInfo error;

    /**
     * RAG 阶段失败时可向前端展示的脱敏错误。
     */
    @Data
    @Builder
    public static class ErrorInfo {

        /** 稳定错误码，不包含底层异常文本。 */
        private String code;

        /** 可向当前用户展示的安全错误文案。 */
        private String message;

    }

}
