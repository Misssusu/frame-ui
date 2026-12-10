package com.shiwensoft.frame.aigc.support.exception;

/**
 * AI 演示文稿存量数据异常。
 */
public class AipptDataException extends RuntimeException {

	public AipptDataException(String message) {
		super(message);
	}

	public AipptDataException(String message, Throwable cause) {
		super(message, cause);
	}

}
