package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.aigc.enums.AiTenderVisualStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * AI 标书章节信息图。
 */
@Data
@Schema(description = "AI 标书章节信息图")
public class AiTenderVisualVO {

	@Schema(description = "信息图 ID")
	private Long id;

	@Schema(description = "项目 ID")
	private Long projectId;

	@Schema(description = "章节 ID")
	private Long sectionId;

	@Schema(description = "生成信息图时的章节正文版本")
	private Integer sectionContentVersion;

	@Schema(description = "信息图标题")
	private String title;

	@Schema(description = "生成信息图的原因")
	private String reason;

	@Schema(description = "信息图插入位置的段落锚点")
	private String anchorText;

	@Schema(description = "AntV Infographic 语法")
	private String syntax;

	@Schema(description = "渲染后的 PNG 地址")
	private String imageUrl;

	@Schema(description = "渲染后的 PNG 内容摘要")
	private String imageHash;

	@Schema(description = "信息图状态")
	private AiTenderVisualStatusEnum status;

}
