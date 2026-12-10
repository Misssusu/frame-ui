package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes;

import lombok.Data;

import java.util.List;

/**
 * Dify Workflow 节点配置
 * <p>
 * 用于在工作流中调用外部 Dify 平台的 Workflow 能力
 * 响应模式由 AiFlowContext.isStream() 自动判断
 *
 * @author frame
 * @date 2025/12/22
 */
@Data
public class AiDifyNode {

	/**
	 * Dify 服务地址
	 * 示例: https://api.dify.ai/v1
	 */
	private String baseUrl;

	/**
	 * Dify API Key
	 * 从 Dify 应用的 "访问API" 页面获取
	 */
	private String apiKey;

	/**
	 * Workflow 输入参数映射
	 * key: Dify Workflow 中定义的输入变量名
	 * value: 参数值或模板变量 (如 ${arg1})
	 */
	private List<DifyInput> inputs;

	/**
	 * 用户标识
	 * 用于 Dify 端的用户追踪
	 */
	private String userId;

	/**
	 * 超时时间（秒）
	 * 覆盖默认超时配置，建议 30-120
	 */
	private Integer timeoutSeconds;

	/**
	 * 文件映射列表
	 * 将上游节点输出的文件 URL 映射到 Dify Workflow 的文件输入参数
	 * 后端会自动下载文件并上传到 Dify 获取 file_id
	 */
	private List<DifyFileMapping> fileMappings;

	/**
	 * 流式输出时提取的字段名
	 * Dify Workflow 输出中用于提取内容的字段名，默认为 "text"
	 */
	private String outputKey;

	/**
	 * Dify 输入参数
	 */
	@Data
	public static class DifyInput {

		/**
		 * Dify Workflow 中定义的输入变量名
		 */
		private String key;

		/**
		 * 参数值或模板变量 (如 ${arg1})
		 */
		private String value;

	}

	/**
	 * Dify 文件映射
	 */
	@Data
	public static class DifyFileMapping {

		/**
		 * Dify Workflow 中定义的文件输入变量名
		 */
		private String key;

		/**
		 * 文件 URL 模板变量 (如 ${ocr.fileUrl})
		 */
		private String value;

		/**
		 * 文件类型 (document, image 等，默认 document)
		 */
		private String type;

	}

}
