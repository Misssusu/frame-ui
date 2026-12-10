package com.shiwensoft.frame.aigc.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * AI 演示文稿内容项
 *
 * @author pig
 * @date 2026-07-10
 */
@Data
@Schema(description = "AI 演示文稿内容项")
public class AipptContentItemVO {

	/** 内容项标题 */
	@Schema(description = "内容项标题")
	private String title;

	/** 内容项正文 */
	@Schema(description = "内容项正文")
	private String text;

}
