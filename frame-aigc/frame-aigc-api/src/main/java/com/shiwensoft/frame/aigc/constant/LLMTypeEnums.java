package com.shiwensoft.frame.aigc.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * LLM调用类型枚举类
 * 定义了大模型调用的不同类型
 *
 * @author frame
 * @date 2026/02/04
 */
@Getter
@RequiredArgsConstructor
public enum LLMTypeEnums {

	/**
	 * 聊天 - 对话式大模型调用
	 */
	CHAT("chat", "聊天"),

	/**
	 * 向量嵌入 - 文本转向量调用
	 */
	EMBEDDING("embedding", "向量嵌入");

	/**
	 * 类型编码
	 */
	private final String type;

	/**
	 * 类型描述
	 */
	private final String desc;

}
