package com.shiwensoft.frame.aigc.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * AI 演示文稿生成错误。
 *
 * @param code 稳定错误码
 * @param message 用户可读短消息
 */
@Schema(description = "AI 演示文稿生成错误")
public record AipptErrorVO(String code, String message) {
}
