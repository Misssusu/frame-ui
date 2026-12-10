package com.shiwensoft.frame.aigc.enums;

/**
 * AI 标书运行类型
 *
 * @author pig
 * @date 2026-07-26
 */
public enum AiTenderRunTypeEnum {

	/** 解读招标文件 */
	INTERPRET,

	/** 提取招标要求 */
	EXTRACT,

	/** 生成标书大纲 */
	OUTLINE,

	/** 撰写单个章节 */
	WRITE_SECTION,

	/** 撰写全部章节 */
	WRITE_ALL,

	/** 检查标书 */
	CHECK

}
