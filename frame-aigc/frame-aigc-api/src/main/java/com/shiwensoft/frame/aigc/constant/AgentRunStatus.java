package com.shiwensoft.frame.aigc.constant;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Agent 执行状态枚举
 *
 * @author frame
 * @date 2025-01-26
 */
@Getter
@AllArgsConstructor
public enum AgentRunStatus {

    /**
     * 运行中
     */
    RUNNING("0", "运行中"),

    /**
     * 成功
     */
    SUCCESS("1", "成功"),

    /**
     * 失败
     */
    FAILED("2", "失败"),

    /**
     * 已取消
     */
    CANCELLED("3", "已取消");

    /**
     * 状态码
     */
    private final String code;

    /**
     * 状态描述
     */
    private final String description;

    /**
     * 根据状态码获取枚举
     *
     * @param code 状态码
     * @return 枚举值，未找到返回 null
     */
    public static AgentRunStatus fromCode(String code) {
        for (AgentRunStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }

    /**
     * 是否是终态（成功、失败或已取消）
     */
    public boolean isTerminal() {
        return this == SUCCESS || this == FAILED || this == CANCELLED;
    }

    /**
     * 是否成功
     */
    public boolean isSuccess() {
        return this == SUCCESS;
    }

    /**
     * 是否失败
     */
    public boolean isFailed() {
        return this == FAILED;
    }

    /**
     * 是否运行中
     */
    public boolean isRunning() {
        return this == RUNNING;
    }

    /**
     * 是否已取消
     */
    public boolean isCancelled() {
        return this == CANCELLED;
    }

}
