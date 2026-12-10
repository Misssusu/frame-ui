package com.shiwensoft.frame.aigc.support.attachment;

/**
 * Skill 会话附件准备失败。
 */
public class SkillAttachmentException extends RuntimeException {

	/**
	 * 创建不包含底层异常的附件业务异常。
	 *
	 * @param message 可直接反馈给调用方的失败原因
	 */
	public SkillAttachmentException(String message) {
		super(message);
	}

	/**
	 * 创建保留底层原因的附件业务异常。
	 *
	 * @param message 可直接反馈给调用方的失败原因
	 * @param cause 底层异常
	 */
	public SkillAttachmentException(String message, Throwable cause) {
		super(message, cause);
	}

}
