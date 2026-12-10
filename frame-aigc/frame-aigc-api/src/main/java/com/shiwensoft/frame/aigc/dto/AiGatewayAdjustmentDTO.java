package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * AI 网关额度调整参数。
 *
 * @author frame
 * @date 2026/08/15
 */
@Data
@Schema(description = "AI 网关额度调整")
public class AiGatewayAdjustmentDTO {

	@NotBlank(message = "额度周期不能为空")
	@Pattern(regexp = "DAILY|TOTAL", message = "额度周期不合法")
	@Schema(description = "额度周期：DAILY/TOTAL")
	private String periodType;

	@NotNull(message = "调整 Token 数不能为空")
	@Schema(description = "增量调整 Token 数，可为负数，不能为 0")
	private Long adjustmentTokens;

	@NotBlank(message = "调整原因不能为空")
	@Size(min = 5, max = 200, message = "调整原因长度必须在 5 到 200 个字符之间")
	@Schema(description = "调整原因，5 到 200 字")
	private String reason;

}
