package com.shiwensoft.frame.aigc.constant;

import cn.hutool.core.util.StrUtil;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Knowhere 文档解析任务状态枚举
 * <p>
 * 对应 Knowhere 官方 Job 接口返回的 status 字段，用于轮询解析进度并分发处理逻辑。
 *
 * @author frame
 * @date 2026/06/21
 */
@Getter
@RequiredArgsConstructor
public enum KnowhereJobStatusEnums {

    /**
     * 解析完成
     * <p>
     * Job 已成功结束，可下载结果 ZIP 并读取 chunks.json
     */
    DONE("done"),

    /**
     * 解析失败
     * <p>
     * Job 处理过程中发生错误，需读取 error.message 获取失败原因
     */
    FAILED("failed");

    /**
     * Knowhere 接口返回的状态码
     */
    private final String code;

    /**
     * 判断给定状态码是否匹配当前枚举
     * @param status Knowhere 返回的 status 字段
     * @return 匹配返回 true，否则 false
     */
    public boolean match(String status) {
        return StrUtil.equals(this.code, status);
    }

}
