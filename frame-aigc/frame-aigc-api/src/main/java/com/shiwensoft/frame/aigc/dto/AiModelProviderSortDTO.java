package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * AI 模型厂商排序。
 *
 * @author frame
 * @date 2026-06-12
 */
@Data
@Schema(description = "AI 模型厂商排序")
public class AiModelProviderSortDTO {

	@NotEmpty(message = "厂商ID列表不能为空")
	@Schema(description = "厂商ID列表")
	private List<Long> providerIds;

}
