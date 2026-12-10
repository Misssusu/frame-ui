package com.shiwensoft.frame.aigc.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * AI 演示文稿单个内容页生成进度。
 *
 * @param completed 已完成内容页数
 * @param total 内容页总数
 * @param slide 本次完成的内容页
 */
@Schema(description = "AI 演示文稿单个内容页生成进度")
public record AipptContentPageProgressVO(Integer completed, Integer total, AipptSlideVO slide) {
}
