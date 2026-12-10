package com.shiwensoft.frame.aigc.dto;

import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * AI 演示文稿幻灯片生成参数
 *
 * @author pig
 * @date 2026-07-10
 */
@Data
@Schema(description = "AI 演示文稿幻灯片生成参数")
public class AipptSlidesGenerateDTO {

	/** 项目ID */
	@NotNull(message = "项目ID不能为空")
	@Positive(message = "项目ID必须为正数")
	@Schema(description = "项目ID", requiredMode = Schema.RequiredMode.REQUIRED)
	private Long projectId;

	/** 演示文稿大纲 */
	@Valid
	@NotNull(message = "演示文稿大纲不能为空")
	@Schema(description = "演示文稿大纲", requiredMode = Schema.RequiredMode.REQUIRED)
	private AipptOutlineVO outline;

	/** 模板ID */
	@NotNull(message = "模板ID不能为空")
	@Positive(message = "模板ID必须为正数")
	@Schema(description = "模板ID", requiredMode = Schema.RequiredMode.REQUIRED)
	private Long templateId;

	/** 模板版本 */
	@NotNull(message = "模板版本不能为空")
	@Positive(message = "模板版本必须为正数")
	@Schema(description = "模板版本", requiredMode = Schema.RequiredMode.REQUIRED)
	private Integer templateVersion;

	/** 生成模型名称 */
	@NotBlank(message = "生成模型名称不能为空")
	@Size(max = 128, message = "生成模型名称长度不能超过128个字符")
	@Schema(description = "生成模型名称", requiredMode = Schema.RequiredMode.REQUIRED)
	private String modelName;

}
