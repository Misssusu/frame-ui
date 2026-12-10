package com.shiwensoft.frame.aigc.support.aitender;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.support.exception.AiTenderBadRequestException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderDataException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderNotFoundException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderStateConflictException;
import lombok.experimental.UtilityClass;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * AI 投标对外错误信息脱敏器。
 */
@UtilityClass
public class AiTenderErrorSanitizer {

	/** 对外错误信息最大字符数 */
	public static final int MAX_MESSAGE_LENGTH = 500;

	/** 未识别异常的统一提示 */
	public static final String UNKNOWN_ERROR_MESSAGE = "处理失败，请稍后重试";

	private static final Pattern URL_QUERY = Pattern
		.compile("(?i)\\b((?:https?|jdbc:[a-z0-9]+)://[^\\s?]+)\\?[^\\s#]*");

	private static final Pattern CREDENTIAL = Pattern.compile(
			"(?i)(?<![\\p{Alnum}_-])[\"']?(?:access[_-]?token|refresh[_-]?token|token|password|passwd|pwd"
					+ "|api[_-]?key|authorization|密码|密钥)"
					+ "[\"']?\\s*[:=]\\s*(?:Bearer\\s+)?(?:\"[^\"]*\"|'[^']*'|[^\\s,;}\\]]+)");

	private static final Pattern WHITESPACE = Pattern.compile("(?:\\R|[\\s\\p{Z}])+");

	/**
	 * 提取业务异常并移除凭据、地址与过长细节。
	 * @param throwable 原始异常
	 * @return 可公开的错误信息
	 */
	public static String safeMessage(Throwable throwable) {
		Throwable businessError = findBusinessError(throwable);
		if (businessError == null || StrUtil.isBlank(businessError.getMessage())) {
			return UNKNOWN_ERROR_MESSAGE;
		}
		String message = StrUtil.trim(WHITESPACE.matcher(businessError.getMessage()).replaceAll(StrUtil.SPACE));
		message = URL_QUERY.matcher(message).replaceAll("$1?[查询参数已移除]");
		message = CREDENTIAL.matcher(message).replaceAll("[敏感信息已移除]");
		message = StrUtil.trim(WHITESPACE.matcher(message).replaceAll(StrUtil.SPACE));
		if (StrUtil.isEmpty(message)) {
			return UNKNOWN_ERROR_MESSAGE;
		}
		if (message.length() <= MAX_MESSAGE_LENGTH) {
			return message;
		}
		int end = MAX_MESSAGE_LENGTH;
		if (Character.isHighSurrogate(message.charAt(end - 1))) {
			end--;
		}
		return message.substring(0, end);
	}

	private static Throwable findBusinessError(Throwable throwable) {
		Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
		Throwable current = throwable;
		while (current != null && visited.add(current)) {
			if (current instanceof AiTenderBadRequestException
					|| current instanceof AiTenderNotFoundException
					|| current instanceof AiTenderStateConflictException
					|| current instanceof AiTenderDataException) {
				return current;
			}
			current = current.getCause();
		}
		return null;
	}

}
