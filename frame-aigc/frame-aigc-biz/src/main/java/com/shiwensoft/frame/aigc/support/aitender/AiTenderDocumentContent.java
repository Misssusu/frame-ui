package com.shiwensoft.frame.aigc.support.aitender;

/**
 * AI 投标导出文档。
 *
 * @param filename 文件名
 * @param bytes 文件内容
 */
public record AiTenderDocumentContent(String filename, byte[] bytes) {

	public AiTenderDocumentContent {
		bytes = bytes.clone();
	}

	/**
	 * 返回导出文件字节的副本。
	 * @return 文件字节副本
	 */
	@Override
	public byte[] bytes() {
		return bytes.clone();
	}

}
