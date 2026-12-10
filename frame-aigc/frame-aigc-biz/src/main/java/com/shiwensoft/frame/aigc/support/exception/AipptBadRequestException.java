package com.shiwensoft.frame.aigc.support.exception;

/**
 * AI 演示文稿请求参数异常。
 */
public class AipptBadRequestException extends RuntimeException {

	public AipptBadRequestException(String message) {
		super(message);
	}

	public AipptBadRequestException(String message, Throwable cause) {
		super(message, cause);
	}

}
