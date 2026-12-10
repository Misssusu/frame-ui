package com.shiwensoft.frame.aigc.dto;

import lombok.Data;

/**
 * AI提示词模板优化数据传输对象
 * <p>
 * 用于传输优化提示词模板的参数，与AiPromptDTO类似但使用content字段而非prompt
 *
 * @author frame
 * @date 2025-12-13
 */
@Data
public class AiPromptTemplateOptimizeDTO {

	/**
	 * AI模型名称
	 * <p>
	 * 指定要使用的AI模型（如：gpt-3.5-turbo、gpt-4、claude等）
	 */
	private String modelName;

	/**
	 * 模板内容
	 * <p>
	 * 原始的模板内容，可能包含${variableName}格式的变量占位符
	 */
	private String content;

	/**
	 * 系统提示词
	 * <p>
	 * 设定AI的角色和行为规范，应包含模板变量保护指令
	 */
	private String systemPrompt;

	/**
	 * 温度参数
	 * <p>
	 * 控制AI输出的随机性，取值范围0-2，值越高输出越随机和创造性，值越低输出越确定和保守
	 */
	private Double temperature;

	/**
	 * 提示词模板类型
	 * <p>
	 * 模板类型标识：default（默认）、concise（简洁）、detailed（详细）
	 */
	private String template;

}
