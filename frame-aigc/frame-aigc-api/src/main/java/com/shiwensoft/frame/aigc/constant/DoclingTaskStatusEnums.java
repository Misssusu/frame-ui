package com.shiwensoft.frame.aigc.constant;

import cn.hutool.core.util.StrUtil;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Docling 文档解析任务状态枚举
 * <p>
 * 对应 Docling /v1/status/poll 接口返回的 task_status 字段，用于轮询解析进度并分发处理逻辑。
 * 其余如 pending、started 等中间态无需建模，统一等待下次轮询。
 *
 * @author frame
 * @date 2026/06/21
 */
@Getter
@RequiredArgsConstructor
public enum DoclingTaskStatusEnums {

    /**
     * 解析成功
     * <p>
     * 任务已成功结束，可下载结果 ZIP 并处理图片与 Markdown
     */
    SUCCESS("success"),

    /**
     * 解析失败
     * <p>
     * 任务处理过程中发生错误，需读取 error 字段获取失败原因
     */
    FAILURE("failure");

    /**
     * Docling 接口返回的状态码
     */
    private final String code;

    /**
     * 判断给定状态码是否匹配当前枚举
     * @param status Docling 返回的 task_status 字段
     * @return 匹配返回 true，否则 false
     */
    public boolean match(String status) {
        return StrUtil.equals(this.code, status);
    }

}
