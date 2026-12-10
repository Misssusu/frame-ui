package com.shiwensoft.frame.aigc.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * AI 演示文稿模板版式清单。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "AI 演示文稿模板版式清单")
public class AipptTemplateManifestVO {

	@Schema(description = "清单结构版本")
	private Integer schemaVersion;

	@Schema(description = "版式列表")
	private List<AipptTemplateLayoutVO> layouts;

}
