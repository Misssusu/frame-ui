package com.shiwensoft.frame.aigc.dto;

import com.shiwensoft.frame.aigc.enums.AipptVisualKindEnum;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 单页视觉重生成参数。 */
@Data
public class AipptVisualRegenerateDTO {

	/** 由路径参数写入，不接受请求体覆盖。 */
	private Long projectId;

	@NotNull(message = "项目版本不能为空")
	@PositiveOrZero(message = "项目版本不能为负数")
	private Integer projectVersion;

	@NotNull(message = "页面序号不能为空")
	@Positive(message = "页面序号必须为正数")
	private Integer pageIndex;

	@NotNull(message = "目标可视化类型不能为空")
	private AipptVisualKindEnum targetKind;

	@NotBlank(message = "生成模型名称不能为空")
	@Size(max = 128, message = "生成模型名称长度不能超过128个字符")
	private String modelName;

}
