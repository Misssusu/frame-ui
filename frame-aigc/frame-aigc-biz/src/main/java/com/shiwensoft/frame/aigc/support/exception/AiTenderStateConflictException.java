package com.shiwensoft.frame.aigc.support.exception;

/**
 * AI 投标状态冲突异常。
 */
public class AiTenderStateConflictException extends RuntimeException {

	/**
	 * 创建工作流状态冲突异常。
	 * @param message 错误信息
	 */
	public AiTenderStateConflictException(String message) {
		super(message);
	}

}
