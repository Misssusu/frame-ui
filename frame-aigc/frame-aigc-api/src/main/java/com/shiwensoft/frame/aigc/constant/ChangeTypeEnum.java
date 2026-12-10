package com.shiwensoft.frame.aigc.constant;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 提示词变更类型枚举
 *
 * @author frame
 * @date 2025-12-13
 */
@Getter
@AllArgsConstructor
public enum ChangeTypeEnum {

	/**
	 * 新建
	 */
	CREATE("CREATE", "新建"),

	/**
	 * 更新
	 */
	UPDATE("UPDATE", "更新"),

	/**
	 * 回滚
	 */
	ROLLBACK("ROLLBACK", "回滚");

	/**
	 * 编码
	 */
	private final String code;

	/**
	 * 描述
	 */
	private final String desc;
}
