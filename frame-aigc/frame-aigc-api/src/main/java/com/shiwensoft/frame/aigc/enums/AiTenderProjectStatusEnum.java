package com.shiwensoft.frame.aigc.enums;

/**
 * AI 标书项目状态
 *
 * @author pig
 * @date 2026-07-26
 */
public enum AiTenderProjectStatusEnum {

	/** 已上传 */
	UPLOADED,

	/** 解读中 */
	INTERPRETING,

	/** 解读完成 */
	INTERPRETED,

	/** 要求提取中 */
	EXTRACTING,

	/** 要求已就绪 */
	REQUIREMENTS_READY,

	/** 大纲生成中 */
	OUTLINING,

	/** 大纲已就绪 */
	OUTLINE_READY,

	/** 撰写中 */
	WRITING,

	/** 初稿已就绪 */
	DRAFT_READY,

	/** 检查中 */
	CHECKING,

	/** 检查完成 */
	CHECKED,

	/** 失败 */
	FAILED

}
