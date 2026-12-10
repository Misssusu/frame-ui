package com.shiwensoft.frame.aigc.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * AI 问数数据报告生成状态。
 */
@Getter
@RequiredArgsConstructor
public enum AiDataReportStatusEnums {

	/**
	 * 生成中
	 */
	GENERATING("GENERATING", "生成中"),

	/**
	 * 生成成功
	 */
	SUCCESS("SUCCESS", "可用"),

	/**
	 * 生成失败
	 */
	FAILED("FAILED", "生成失败");

	/**
	 * 状态编码
	 */
	private final String code;

	/**
	 * 状态描述
	 */
	private final String description;

}
