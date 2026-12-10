package com.shiwensoft.frame.aigc.constant;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 审校命中处理状态。
 */
@Getter
@AllArgsConstructor
public enum ProofreadHandleStatusEnum {

	PENDING("PENDING"),
	APPLIED("APPLIED"),
	IGNORED("IGNORED"),
	MANUAL("MANUAL"),
	AFFECTED("AFFECTED");

	private final String code;

	public static boolean supports(String code) {
		return Arrays.stream(values()).anyMatch(status -> status.code.equals(code));
	}
}
