package com.shiwensoft.frame.aigc.support.exception;

/**
 * AI 演示文稿不存在异常。
 */
public class AipptNotFoundException extends RuntimeException {

	public AipptNotFoundException(String message) {
		super(message);
	}

}
