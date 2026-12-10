package com.shiwensoft.frame.aigc.constant;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 模板引擎类型枚举
 *
 * @author frame
 * @date 2025-12-13
 */
@Getter
@AllArgsConstructor
public enum TemplateTypeEnum {

	/**
	 * FreeMarker 模板引擎
	 */
	FREEMARKER("FREEMARKER", "FreeMarker模板"),

	/**
	 * String Template 引擎（Spring AI）
	 */
	STRING_TEMPLATE("STRING_TEMPLATE", "StringTemplate模板");

	/**
	 * 编码
	 */
	private final String code;

	/**
	 * 描述
	 */
	private final String desc;
}
