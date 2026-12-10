package com.shiwensoft.frame.aigc.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** PigWork 发布包类型；编码与现有数据库及接口保持一致。 */
@Getter
@RequiredArgsConstructor
public enum AiWorkPackageTypeEnum {

	/** 增量更新包。 */
	BUNDLE("1"),
	/** 全量安装包。 */
	INSTALLER("2");

	/** 数据库及接口编码。 */
	private final String code;

}
