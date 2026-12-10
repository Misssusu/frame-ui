package com.shiwensoft.frame.aigc.constant;

import cn.hutool.core.util.StrUtil;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * PaddleOCR 文档解析任务状态枚举
 * <p>
 * 对应 PaddleOCR Job 接口返回的 state 字段，用于轮询解析进度并分发处理逻辑。
 * 其余如 pending、running 等中间态无需建模，统一等待下次轮询。
 *
 * @author frame
 * @date 2026/06/21
 */
@Getter
@RequiredArgsConstructor
public enum PpOcrJobStatusEnums {

    /**
     * 解析完成
     * <p>
     * Job 已成功结束，可下载结果 JSONL 并提取 Markdown 内容
     */
    DONE("done"),

    /**
     * 解析失败
     * <p>
     * Job 处理过程中发生错误，需读取 errorMsg 获取失败原因
     */
    FAILED("failed");

    /**
     * PaddleOCR 接口返回的状态码
     */
    private final String code;

    /**
     * 判断给定状态码是否匹配当前枚举
     * @param state PaddleOCR 返回的 state 字段
     * @return 匹配返回 true，否则 false
     */
    public boolean match(String state) {
        return StrUtil.equals(this.code, state);
    }

}
