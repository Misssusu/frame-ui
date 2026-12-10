package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.aigc.enums.AipptSseEventType;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * AI 演示文稿生成 SSE 事件体。
 *
 * @param type 事件类型
 * @param data 事件数据
 * @param timestamp 事件时间
 * @param <T> 数据类型
 */
@Schema(description = "AI 演示文稿生成 SSE 事件")
public record AipptSseEvent<T>(AipptSseEventType type, T data, long timestamp) {

	public static <T> AipptSseEvent<T> of(AipptSseEventType type, T data) {
		return new AipptSseEvent<>(type, data, System.currentTimeMillis());
	}

}
