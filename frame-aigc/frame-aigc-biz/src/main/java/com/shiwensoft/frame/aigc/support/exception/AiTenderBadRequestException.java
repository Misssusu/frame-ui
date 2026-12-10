package com.shiwensoft.frame.aigc.support.exception;

/**
 * AI 投标请求参数异常。
 */
public class AiTenderBadRequestException extends RuntimeException {

	/**
	 * 创建请求参数异常。
	 * @param message 错误信息
	 */
	public AiTenderBadRequestException(String message) {
		super(message);
	}

	/**
	 * 创建带原始原因的请求参数异常。
	 * @param message 错误信息
	 * @param cause 原始原因
	 */
	public AiTenderBadRequestException(String message, Throwable cause) {
		super(message, cause);
	}

}
