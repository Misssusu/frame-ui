package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * AI 网关用户账户批量开通参数。
 *
 * @author frame
 * @date 2026/08/15
 */
@Data
@Schema(description = "AI 网关用户账户批量开通参数")
public class AiGatewayAccountBatchOpenDTO {

	@NotEmpty(message = "用户不能为空")
	@Size(max = 200, message = "单次最多开通 200 个用户")
	@Schema(description = "要开通网关账户的用户ID列表")
	private List<Long> userIds;

}
