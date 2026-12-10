package com.shiwensoft.frame.aigc.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 知识库模式枚举
 * <p>
 * 定义了知识库的两种检索模式：通用模式(Q2A)和客服模式(Q2Q)
 *
 * @author frame
 * @date 2024-12-16
 */
@Getter
@RequiredArgsConstructor
public enum KnowledgeModeEnums {

	/**
	 * 通用模式 (Q2A - Question to Answer)
	 * <ul>
	 *     <li>ai_slice.content: "## Q\nA"</li>
	 *     <li>向量化内容: "文档名\n## Q\nA"</li>
	 *     <li>metadata.type = "0" (ANSWER)</li>
	 *     <li>适用场景: 文档检索、知识库问答、语义搜索</li>
	 * </ul>
	 */
	GENERAL("0", "通用模式", "Q2A"),

	/**
	 * 客服模式 (Q2Q - Question to Question)
	 * <ul>
	 *     <li>ai_slice.content: "Q" (仅问题)</li>
	 *     <li>向量化内容: "Q" (不添加文档名)</li>
	 *     <li>metadata.type = "1" (QUESTION)</li>
	 *     <li>metadata.answerText: 完整答案</li>
	 *     <li>适用场景: FAQ、客服问答、精确匹配</li>
	 *     <li>阈值要求: 0.9 (高精度匹配)</li>
	 * </ul>
	 */
	SERVICE("1", "客服模式", "Q2Q");

	/**
	 * 模式代码
	 */
	private final String mode;

	/**
	 * 模式描述
	 */
	private final String desc;

	/**
	 * 模式类型标识
	 */
	private final String type;

	/**
	 * 根据模式代码获取枚举
	 * @param mode 模式代码
	 * @return 枚举实例，未找到时返回 GENERAL
	 */
	public static KnowledgeModeEnums fromMode(String mode) {
		for (KnowledgeModeEnums modeEnum : values()) {
			if (modeEnum.getMode().equals(mode)) {
				return modeEnum;
			}
		}
		return GENERAL; // 默认返回通用模式
	}

	/**
	 * 判断是否为客服模式
	 * @param mode 模式代码
	 * @return true-客服模式, false-其他模式
	 */
	public static boolean isServiceMode(String mode) {
		return SERVICE.getMode().equals(mode);
	}

	/**
	 * 判断是否为通用模式
	 * @param mode 模式代码
	 * @return true-通用模式, false-其他模式
	 */
	public static boolean isGeneralMode(String mode) {
		return GENERAL.getMode().equals(mode);
	}

}
