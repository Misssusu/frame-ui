package com.shiwensoft.frame.aigc.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** PigWork 发布状态；编码与现有数据库及接口保持一致。 */
@Getter
@RequiredArgsConstructor
public enum AiWorkReleaseStatusEnum {

	/** 草稿。 */
	DRAFT("0"),
	/** 已发布。 */
	PUBLISHED("1"),
	/** 已撤回。 */
	REVOKED("2");

	/** 数据库及接口编码。 */
	private final String code;

}
