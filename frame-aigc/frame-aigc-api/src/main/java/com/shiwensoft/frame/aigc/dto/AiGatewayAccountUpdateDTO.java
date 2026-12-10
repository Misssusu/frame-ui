package com.shiwensoft.frame.aigc.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * AI 网关账户配置。
 *
 * @author frame
 * @date 2026/08/15
 */
@Data
@Schema(description = "AI 网关账户配置")
public class AiGatewayAccountUpdateDTO {

	@Pattern(regexp = "[01]", message = "status 只能为 0 或 1")
	@Schema(description = "账户状态，YesNoEnum 编码：1启用，0停用")
	private String status;

	@Min(value = 0, message = "RPM 不能小于 0")
	@Schema(description = "RPM限制，null 表示不限或继承租户")
	private Integer rpmLimit;

	@Min(value = 0, message = "TPM 不能小于 0")
	@Schema(description = "TPM限制，null 表示不限或继承租户")
	private Long tpmLimit;

	@Min(value = 0, message = "并发限制不能小于 0")
	@Schema(description = "并发限制，null 表示不限或继承租户")
	private Integer concurrencyLimit;

	@Size(max = 16384, message = "IP 规则不能超过 16384 个字符")
	@Schema(description = "租户默认策略允许的来源IP，支持逗号或换行分隔；blank 表示全部来源")
	private String allowedIps;

	@Schema(description = "仅租户默认策略可设置的网关脱敏开关，省略时保留原值")
	private Boolean gatewayMaskingEnabled;

	/** 数量与长度由服务层校验，避免校验异常和操作日志带出词值；只写不序列化。 */
	@JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
	@lombok.ToString.Exclude
	@Schema(description = "仅租户默认策略可设置的自定义脱敏词，最多200项，每项1至256字符；省略时保留原值，空列表清空")
	private List<String> gatewayMaskingWords;

}
