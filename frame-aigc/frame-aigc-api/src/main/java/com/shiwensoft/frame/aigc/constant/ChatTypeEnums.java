package com.shiwensoft.frame.aigc.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldNameConstants;

/**
 * 聊天类型枚举
 * <p>
 * 定义了系统支持的各种聊天模式，每种模式对应不同的处理逻辑和功能特性。
 * 通过 datasetId 字段区分不同的聊天类型：
 * <ul>
 *   <li>负数 ID：特殊功能模式（函数调用、数据库查询、图片生成等）</li>
 *   <li>0：简单聊天模式（无知识库）</li>
 *   <li>正数 ID：知识库聊天模式（RAG）</li>
 * </ul>
 *
 * @author frame
 * @date 2024/4/19
 */
@Getter
@RequiredArgsConstructor
@FieldNameConstants
public enum ChatTypeEnums {

	/**
	 * 功能聊天模式
	 * <p>
	 * 支持函数调用和工具使用的聊天模式，可以执行特定功能操作
	 */
	FUNCTION_CHAT(-1L, "functionChat"),
	/**
	 * 简单聊天模式
	 * <p>
	 * 基础的问答聊天模式，不涉及知识库和函数调用
	 */
	SIMPLE_CHAT(0L, "simpleChat"),
	/**
	 * 数据库聊天模式
	 * <p>
	 * 支持自然语言转SQL，可以查询和分析数据库数据
	 */
	DATABASE_CHAT(-2L, "databaseChat"),
	/**
	 * 图片生成模式
	 * <p>
	 * 文本转图片功能，根据描述生成对应的图片
	 */
	IMAGE_CHAT(-3L, "text2ImageChat"),

	/**
	 * 脑图生成模式
	 * <p>
	 * 将文本内容转换为思维导图（MarkMap格式）
	 */
	MARKMAP_CHAT(-4L, "text2MarkMapChat"),

	/**
	 * 流程编排模式
	 * <p>
	 * 支持复杂的AI工作流编排，可以组合多个AI能力
	 */
	FLOW_CHAT(-5L, "functionChat"),
	/**
	 * JSON聊天模式
	 * <p>
	 * 强制输出JSON格式的聊天模式，适合结构化数据交互
	 */
	JSON_CHAT(-6L, "jsonChat"),

	/**
	 * 推理聊天模式
	 * <p>
	 * 增强推理能力的聊天模式，适合复杂逻辑分析和推理任务
	 */
	REASON_CHAT(-7L, "reasonChat"),

	/**
	 * MCP聊天模式
	 * <p>
	 * 支持模型上下文协议（Model Context Protocol）的聊天模式
	 */
	MCP_CHAT(-8L, "mcpChat"),

	/**
	 * 信息图生成模式
	 * <p>
	 * 将文本描述转换为精美的信息图（Infographic）
	 */
	INFOGRAPHIC_CHAT(-9L, "infographicChatRule"),

	/**
	 * Skill聊天模式
	 * <p>
	 * 支持AI技能(Skills)的聊天模式，使用 LangChain4j Skills API 执行技能
	 */
	SKILL_CHAT(-10L, "skillsChat"),

	/**
	 * Skill CLI 超级模式
	 * <p>
	 * 使用 Claude CLI 执行技能，需要本地安装 Claude 命令
	 */
	SKILL_CLI_CHAT(-12L, "skillsCLIChat"),

	/**
	 * 知识库聊天模式
	 * <p>
	 * 基于向量数据库的知识问答，可以检索相关文档回答问题
	 */
	VECTOR_CHAT(1L, "vectorChat");

	/**
	 * 聊天类型代码
	 * <p>
	 * 用于数据库存储和类型识别
	 */
	private final Long code;

	/**
	 * 聊天类型标识
	 * <p>
	 * 用于前端展示和路由识别
	 */
	private final String type;

	/**
	 * 根据代码获取对应的聊天类型枚举
	 * @param code 聊天类型代码
	 * @return 对应的聊天类型枚举，如果未找到则返回默认的VECTOR_CHAT
	 */
	public static ChatTypeEnums fromCode(Long code) {
		for (ChatTypeEnums value : ChatTypeEnums.values()) {
			if (value.code.equals(code)) {
				return value;
			}
		}
		return VECTOR_CHAT;
	}

}
