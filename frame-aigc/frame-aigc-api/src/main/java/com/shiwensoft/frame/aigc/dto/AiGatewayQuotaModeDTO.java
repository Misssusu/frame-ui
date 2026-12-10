package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * AI 网关额度模式变更参数。
 *
 * @author frame
 * @date 2026/08/15
 */
@Data
@Schema(description = "AI 网关额度模式变更参数")
public class AiGatewayQuotaModeDTO {

	@NotBlank(message = "额度周期不能为空")
	@Pattern(regexp = "DAILY|TOTAL", message = "额度周期不合法")
	@Schema(description = "额度周期：DAILY/TOTAL")
	private String periodType;

	@NotNull(message = "额度模式不能为空")
	@Schema(description = "true 设为有限，false 设为不限或继承")
	private Boolean limited;

	@Min(value = 0, message = "额度不能小于 0")
	@Schema(description = "有限模式下的 Token 上限")
	private Long limitTokens;

	@NotBlank(message = "变更原因不能为空")
	@Size(min = 5, max = 200, message = "变更原因长度必须在 5 到 200 个字符之间")
	@Schema(description = "变更原因，5 到 200 字")
	private String reason;

}
