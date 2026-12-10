package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * AI 模型厂商配置。
 *
 * @author frame
 * @date 2026-06-11
 */
@Data
@Schema(description = "AI 模型厂商配置")
public class AiModelProviderDTO {

	@Schema(description = "主键ID")
	private Long id;

	@Schema(description = "厂商编码")
	@NotBlank(message = "厂商不能为空")
	private String provider;

	@Schema(description = "厂商名称")
	@NotBlank(message = "厂商名称不能为空")
	private String name;

	@Schema(description = "Logo映射Key")
	private String logoKey;

	@Schema(description = "apiKey")
	private String apiKey;

	@Schema(description = "baseUrl")
	private String baseUrl;

	@Schema(description = "厂商排序，越小越靠前")
	private Integer providerSort;

	@Schema(description = "厂商支持能力")
	private String[] providerCapabilities;

	@Schema(description = "扩展数据")
	private String extData;

}
