package com.shiwensoft.frame.aigc.dto;

import com.shiwensoft.frame.aigc.enums.AipptVisualReviewActionEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 单页可视化审阅参数。 */
@Data
@Schema(description = "单页可视化审阅参数")
public class AipptVisualReviewDTO {

	@NotNull(message = "项目版本不能为空")
	@PositiveOrZero(message = "项目版本不能为负数")
	private Integer projectVersion;

	@NotNull(message = "页面序号不能为空")
	@Positive(message = "页面序号必须为正数")
	private Integer pageIndex;

	@NotNull(message = "审阅动作不能为空")
	private AipptVisualReviewActionEnum action;

	@Size(max = 100000, message = "信息图生成语法大小超限")
	private String syntax;

	@Size(max = 500, message = "可视化错误信息长度超限")
	private String errorMessage;

}
