package com.shiwensoft.frame.aigc.constant;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 校对任务状态枚举
 */
@Getter
@AllArgsConstructor
public enum ProofreadJobStatusEnum {

    IN_PROGRESS("1", "进行中"),
    COMPLETED("2", "已完成"),
    FAILED("3", "任务错误");

    private final String code;
    private final String description;
}
