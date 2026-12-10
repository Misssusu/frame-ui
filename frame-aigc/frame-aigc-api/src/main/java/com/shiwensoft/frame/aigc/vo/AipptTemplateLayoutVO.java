package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.aigc.enums.AipptPageTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 演示文稿模板版式清单项。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "AI 演示文稿模板版式清单项")
public class AipptTemplateLayoutVO {

	@Schema(description = "幻灯片ID")
	private String slideId;

	@Schema(description = "页面类型")
	private AipptPageTypeEnum type;

	@Schema(description = "内容容量")
	private Integer capacity;

	@Schema(description = "版式能力（STANDARD、TEXT、VISUAL）")
	private String variant;

}
