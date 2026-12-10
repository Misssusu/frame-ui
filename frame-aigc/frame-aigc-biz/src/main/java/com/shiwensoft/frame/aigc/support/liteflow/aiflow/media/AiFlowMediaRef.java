package com.shiwensoft.frame.aigc.support.liteflow.aiflow.media;

import lombok.Data;

/**
 * AI Flow 运行时媒体引用。
 */
@Data
public class AiFlowMediaRef {

	/**
	 * 文件服务返回的存储名称。
	 */
	private String fileName;

	/**
	 * 用户上传时的原始文件名。
	 */
	private String originalName;

	/**
	 * 客户端上报的 MIME 类型，仅用于展示和提前提示。
	 */
	private String contentType;

	/**
	 * 客户端上报的原始字节数，仅用于提前提示。
	 */
	private Long size;

}
