package com.shiwensoft.frame.aigc.support.exception;

/**
 * AI 投标存量数据异常。
 */
public class AiTenderDataException extends RuntimeException {

	/**
	 * 创建持久化或依赖数据异常。
	 * @param message 错误信息
	 */
	public AiTenderDataException(String message) {
		super(message);
	}

	/**
	 * 创建带原始原因的持久化或依赖数据异常。
	 * @param message 错误信息
	 * @param cause 原始原因
	 */
	public AiTenderDataException(String message, Throwable cause) {
		super(message, cause);
	}

}
