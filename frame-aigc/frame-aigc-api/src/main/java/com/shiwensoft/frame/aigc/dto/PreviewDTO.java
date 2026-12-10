package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

/**
 * 提示词预览 DTO
 *
 * @author frame
 * @date 2025-12-13
 */
@Data
@Schema(description = "提示词预览请求")
public class PreviewDTO {

	/**
	 * 模板内容
	 */
	@Schema(description = "模板内容")
	private String content;

	/**
	 * 模板类型（FREEMARKER/STRING_TEMPLATE）
	 */
	@Schema(description = "模板类型")
	private String templateType;

	/**
	 * 渲染参数
	 */
	@Schema(description = "渲染参数")
	private Map<String, Object> params;
}
