package com.shiwensoft.frame.aigc.dto;

import com.shiwensoft.frame.aigc.entity.AiGatewayAccountEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * AI 网关用户账户批量开通结果。
 *
 * @author frame
 * @date 2026/08/15
 */
@Schema(description = "AI 网关用户账户批量开通结果")
public record AiGatewayAccountBatchOpenResult(
		@Schema(description = "新开通的账户") List<AiGatewayAccountEntity> created,
		@Schema(description = "已存在而跳过的用户ID") List<Long> skippedUserIds) {
}
