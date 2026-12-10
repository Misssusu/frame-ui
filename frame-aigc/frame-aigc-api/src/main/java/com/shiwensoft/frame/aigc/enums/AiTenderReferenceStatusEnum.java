package com.shiwensoft.frame.aigc.enums;

/**
 * AI 标书引用资料处理状态。
 */
public enum AiTenderReferenceStatusEnum {

	/** 正在解析 */
	PARSING,

	/** 可以参与大纲和正文生成 */
	READY,

	/** 解析失败，后续生成自动忽略 */
	FAILED

}
