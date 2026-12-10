package com.shiwensoft.frame.aigc.dto;

import lombok.Data;

/**
 * AI爬虫文档数据传输对象
 * <p>
 * 用于封装爬虫文档的相关数据。
 *
 * @author frame
 * @date 2025/04/30
 */
@Data
public class AiCrawleDocumentDTO {

	/**
	 * 爬取目标URL 需要爬取的网页地址
	 */
	private String url;

	/**
	 * Jina 的 CSS 目标元素选择器，DeepSeek Fetch 不支持此参数
	 */
	private String settings;

}
