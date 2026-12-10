package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * AI 模型厂商连接检测参数。
 *
 * @author frame
 * @date 2026-06-11
 */
@Data
@Schema(description = "AI 模型厂商连接检测参数")
public class AiModelProviderCheckDTO {

	@Schema(description = "模型类型")
	private String modelType;

	@Schema(description = "模型名称")
	private String modelName;

}
