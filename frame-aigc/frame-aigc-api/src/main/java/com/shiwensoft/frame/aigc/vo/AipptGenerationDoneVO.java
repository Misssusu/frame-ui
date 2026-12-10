package com.shiwensoft.frame.aigc.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * AI 演示文稿幻灯片生成完成结果。
 *
 * @param projectId 项目 ID
 * @param templateId 模板 ID
 * @param templateVersion 模板版本
 * @param total 总页数
 */
@Schema(description = "AI 演示文稿幻灯片生成完成结果")
public record AipptGenerationDoneVO(Long projectId, Long templateId,
		Integer templateVersion, Integer total) {
}
