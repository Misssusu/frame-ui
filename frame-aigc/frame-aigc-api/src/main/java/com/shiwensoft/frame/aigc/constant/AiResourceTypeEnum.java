package com.shiwensoft.frame.aigc.constant;

/**
 * AI资源权限类型枚举。
 * <p>
 * 用于区分复用在 ai_dataset_user 表中的资源类型，枚举编码与数据库 resource_type 字段保持一致。
 *
 * @author frame
 * @date 2026-04-24
 */
public enum AiResourceTypeEnum {

	/**
	 * 知识库资源。
	 */
	DATASET("DATASET"),

	/**
	 * AI流程资源。
	 */
	FLOW("FLOW");

	/**
	 * 数据库存储编码。
	 */
	private final String code;

	/**
	 * 创建资源类型枚举。
	 *
	 * @param code 数据库存储编码
	 */
	AiResourceTypeEnum(String code) {
		this.code = code;
	}

	/**
	 * 获取数据库存储编码。
	 *
	 * @return resource_type 字段值
	 */
	public String getCode() {
		return code;
	}

}
