package com.shiwensoft.frame.aigc.support.exception;

/**
 * AI 投标资源不存在异常。
 */
public class AiTenderNotFoundException extends RuntimeException {

	/**
	 * 创建资源不存在异常。
	 * @param message 错误信息
	 */
	public AiTenderNotFoundException(String message) {
		super(message);
	}

}
