package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * AI 模型目录配置。
 *
 * @author frame
 * @date 2026-06-11
 */
@Data
@Schema(description = "AI 模型目录配置")
public class AiModelCatalogDTO {

	@Schema(description = "主键ID")
	private Long id;

	@Schema(description = "厂商记录ID")
	private Long providerId;

	@Schema(description = "厂商编码")
	private String provider;

	@Schema(description = "模型类型")
	private String modelType;

	@Schema(description = "模型名称")
	private String modelName;

	@Schema(description = "平台别名")
	private String name;

	@Schema(description = "是否默认模型")
	private String defaultModel;

	@Schema(description = "是否启用")
	private String enabled;

	@Schema(description = "响应长度")
	private Integer responseLimit;

	@Schema(description = "温度")
	private Double temperature;

	@Schema(description = "topP")
	private Double topP;

	@Schema(description = "图片大小")
	private String imageSize;

	@Schema(description = "图片质量")
	private String imageQuality;

	@Schema(description = "图片风格")
	private String imageStyle;

	@Schema(description = "向量维数")
	private Integer dimensions;

	@Schema(description = "扩展数据")
	private String extData;

}
