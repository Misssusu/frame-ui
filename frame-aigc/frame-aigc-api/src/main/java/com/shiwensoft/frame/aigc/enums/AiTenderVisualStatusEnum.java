package com.shiwensoft.frame.aigc.enums;

/**
 * AI 标书信息图状态。
 */
public enum AiTenderVisualStatusEnum {

	/** 正在生成 AntV 语法 */
	GENERATING,

	/** 等待浏览器渲染并上传 PNG */
	WAIT_RENDER,

	/** 已启用 */
	ENABLED,

	/** 已停用 */
	DISABLED,

	/** 生成或渲染失败 */
	FAILED,

	/** 已逻辑丢弃 */
	DELETED

}
