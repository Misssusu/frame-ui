package com.shiwensoft.frame.aigc.service;

import java.io.InputStream;

/**
 * Word 与 HTML 文档转换。
 */
public interface DocumentConversionService {

	/**
	 * 将 HTML 转换为 DOCX。
	 * @param htmlBytes UTF-8 HTML 字节
	 * @param baseUrl 相对资源基地址，可为空
	 * @return DOCX 字节
	 */
	byte[] htmlToDocx(byte[] htmlBytes, String baseUrl);

	/**
	 * 将 Word 文档转换为 body 内 HTML。
	 * @param inputStream Word 文档流
	 * @return HTML
	 */
	String wordToHtml(InputStream inputStream);
}
