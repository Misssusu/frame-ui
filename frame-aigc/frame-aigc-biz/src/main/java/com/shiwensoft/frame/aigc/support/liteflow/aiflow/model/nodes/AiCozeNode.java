package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes;

import lombok.Data;

import java.util.List;

/**
 * Coze Bot 节点配置
 * <p>
 * 用于在工作流中调用 Coze 平台的 Bot 对话能力
 * 响应模式由 AiFlowContext.isStream() 自动判断
 *
 * @author frame
 * @date 2025/12/24
 */
@Data
public class AiCozeNode {

	/**
	 * Coze API 服务地址
	 * 国内: https://api.coze.cn
	 * 国际: https://api.coze.com
	 */
	private String baseUrl;

	/**
	 * Coze API Token (Personal Access Token)
	 */
	private String apiKey;

	/**
	 * Bot ID (发布后的机器人 ID)
	 */
	private String botId;

	/**
	 * 用户标识 (用于对话隔离和统计)
	 */
	private String userId;

	/**
	 * 会话 ID (可选，用于多轮对话)
	 */
	private String conversationId;

	/**
	 * 超时时间 (秒)
	 */
	private Integer timeoutSeconds = 60;

	/**
	 * 输入参数映射
	 */
	private List<CozeInput> inputs;

	/**
	 * 输出字段名 (从响应中提取的字段，默认 content)
	 */
	private String outputKey = "content";

	/**
	 * Coze 输入参数
	 */
	@Data
	public static class CozeInput {

		/**
		 * 变量名 (用于构建消息)
		 */
		private String key;

		/**
		 * 变量值 (支持模板变量 ${nodeId.field})
		 */
		private String value;

	}

}
