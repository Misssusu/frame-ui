package com.shiwensoft.frame.aigc.constant;

import java.util.Set;

/**
 * AI 演示文稿常量
 *
 * @author pig
 * @date 2026-07-10
 */
public final class AipptConstants {

	/** PPTX 文件内容类型 */
	public static final String PPTX_CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.presentationml.presentation";

	/** 允许生成的页数 */
	public static final Set<Integer> ALLOWED_PAGE_COUNTS = Set.of(8, 12, 16, 20);

	/** 默认生成页数 */
	public static final int DEFAULT_PAGE_COUNT = 12;

	/** 支持的语言 */
	public static final Set<String> SUPPORTED_LANGUAGES = Set.of("zh-CN", "en");

	/** 单页内容项最小数量 */
	public static final int CONTENT_ITEMS_MIN_COUNT = 1;

	/** 单页内容项最大数量 */
	public static final int CONTENT_ITEMS_MAX_COUNT = 4;

	/** 幻灯片标题最大长度 */
	public static final int SLIDE_TITLE_MAX_LENGTH = 60;

	/** 幻灯片内容项标题最大长度 */
	public static final int SLIDE_ITEM_TITLE_MAX_LENGTH = 30;

	/** 幻灯片内容项正文最大长度 */
	public static final int SLIDE_ITEM_TEXT_MAX_LENGTH = 120;

	/** 目录内容项正文最大长度 */
	public static final int CONTENTS_ITEM_TEXT_MAX_LENGTH = 60;

	/** 单张目录页最多展示的章节数量 */
	public static final int CONTENTS_ITEMS_MAX_COUNT = 6;

	/** 大纲标题类字段最大长度 */
	public static final int OUTLINE_SHORT_TEXT_MAX_LENGTH = 255;

	/** 大纲简介、要点类字段最大长度 */
	public static final int OUTLINE_LONG_TEXT_MAX_LENGTH = 1000;

	/** 项目内容最大字节数（5MB） */
	public static final long PROJECT_CONTENT_MAX_BYTES = 5L * 1024 * 1024;

	/** 大纲模型输出最大字节数（512KB） */
	public static final long OUTLINE_OUTPUT_MAX_BYTES = 512L * 1024;

	/** 幻灯片模型输出最大字节数（2MB） */
	public static final long SLIDES_OUTPUT_MAX_BYTES = 2L * 1024 * 1024;

	/** 单页 JSONL 最大字节数（128KB） */
	public static final long SLIDE_LINE_MAX_BYTES = 128L * 1024;

	/** 模板最大幻灯片数量 */
	public static final int TEMPLATE_MAX_SLIDES = 200;

	/** 模板版式数量 */
	public static final int TEMPLATE_LAYOUT_COUNT = 9;

	/** 模板 JSON 最大嵌套深度 */
	public static final int TEMPLATE_JSON_MAX_DEPTH = 100;

	/** 模板 JSON 单个字符串最大字符数 */
	public static final int TEMPLATE_JSON_MAX_STRING_LENGTH = 1024 * 1024;

	private AipptConstants() {
	}

}
