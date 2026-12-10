package com.shiwensoft.frame.aigc.dto;

import com.shiwensoft.frame.aigc.enums.AiTenderRunTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * AI 标书运行启动参数
 *
 * @author pig
 * @date 2026-07-26
 */
@Data
@Schema(description = "AI 标书运行启动参数")
public class AiTenderRunStartDTO {

	/** 运行类型 */
	@NotNull(message = "运行类型不能为空")
	@Schema(description = "运行类型", requiredMode = Schema.RequiredMode.REQUIRED)
	private AiTenderRunTypeEnum runType;

	/** 章节ID，章节撰写时必填 */
	@Positive(message = "章节ID必须为正数")
	@Schema(description = "章节ID，章节撰写时必填")
	private Long sectionId;

	/** 生成模型名称 */
	@Size(max = 128, message = "生成模型名称长度不能超过128个字符")
	@Schema(description = "生成模型名称，为空时使用项目模型或默认模型")
	private String modelName;

	/** 是否终止当前写作任务并重试 */
	@Schema(description = "是否终止当前写作任务并从未完成章节重试，仅章节撰写任务支持")
	private Boolean retry;

}
