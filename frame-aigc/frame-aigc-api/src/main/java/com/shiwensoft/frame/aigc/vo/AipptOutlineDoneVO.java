package com.shiwensoft.frame.aigc.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * AI 演示文稿大纲生成完成结果。
 *
 * @param outlineText 待用户确认的 Markdown 大纲文本
 */
@Schema(description = "AI 演示文稿大纲生成完成结果")
public record AipptOutlineDoneVO(String outlineText) {
}
