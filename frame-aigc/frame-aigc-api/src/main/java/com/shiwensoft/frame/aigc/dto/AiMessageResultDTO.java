package com.shiwensoft.frame.aigc.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * AI消息结果数据传输对象
 * <p>
 * 用于封装AI模型返回的消息内容、推理过程、相关资源链接等信息
 *
 * @author frame
 * @date 2024/5/28
 */
@Data
public class AiMessageResultDTO {

	/** 消息键 */
	String messageKey;

	/**
	 * 返回消息的内容
	 * <p>
	 * AI模型生成的主要文本回复内容
	 */
	String message;

	/**
	 * 推理内容
	 * <p>
	 * AI模型的推理过程或思考链路的详细记录
	 */
	String reasoningContent;

	/**
	 * 相关资源链接列表
	 * <p>
	 * 与回答相关的外部资源或参考文档链接
	 */
	List<ExtLink> extLinks = new ArrayList<>();

	/** 工具信息 */
	private ToolInfo toolInfo;

	/** ACP Agent 执行信息 */
	private AgentInfo agentInfo;

	/** Agent 等待用户回答的问题及处理状态。 */
	private QuestionInfo questionInfo;

	/** 当前 SSE 帧携带的 RAG 溯源事件。 */
	private RagTraceEventDTO traceEvent;

	/**
	 * 文件路径
	 * <p>
	 * 生成的文件或资源的存储路径
	 */
	String path;

	/**
	 * 图表ID
	 * <p>
	 * 生成的图表的唯一标识符
	 */
	String chartId;

	/**
	 * 图表类型
	 * <p>
	 * 生成的图表的类型（如：柱状图、折线图、饼图等）
	 */
	String chartType;

	/**
	 * 消息流是否结束标志
	 * <p>
	 * true表示消息流已结束，false表示还有后续消息
	 */
	boolean finish;

	/** 确认表单 */
	String confirmForm;

	/** 功能名称 */
	String functionName;

	/**
	 * 相似问题列表
	 * <p>
	 * AI推荐的与当前回答相关的问题，便于用户继续追问
	 */
	private List<SimilarQuestion> similarQuestions = new ArrayList<>();

	/**
	 * 匹配到的标准问题（仅客服模式）
	 * <p>
	 * 客服模式下，返回匹配到的标准问题文本
	 */
	private String matchedQuestion;

	/**
	 * 相似度（仅客服模式，范围 0-1）
	 * <p>
	 * 用户问题与标准问题的相似度得分
	 */
	private Double similarity;

	/**
	 * 答案附图列表（仅客服模式）
	 * <p>
	 * 标准问答的附图URL列表
	 */
	private List<String> answerImages;

	/**
	 * 信息图语法（仅信息图生成模式）
	 * <p>
	 * AntV Infographic 语法文本，用于前端渲染信息图
	 */
	private String infographicSyntax;

	/**
	 * 信息图状态（仅信息图生成模式）
	 * <p>
	 * 信息图渲染状态: idle(空闲), loading(加载中), success(成功), error(错误)
	 */
	private String infographicStatus;

	/**
	 * 无参构造方法
	 */
	public AiMessageResultDTO() {
	}

	/**
	 * 构造方法，创建包含指定消息的AiMessageResultDTO对象
	 * @param message 消息内容
	 */
	public AiMessageResultDTO(String message) {
		this.message = message;
	}

	/**
	 * 构造方法，创建AiMessageResultDTO对象
	 * @param message 消息内容
	 * @param path 路径信息
	 */
	public AiMessageResultDTO(String message, String path) {
		this.message = message;
		this.path = path;
	}

	/**
	 * 构造方法，创建AiMessageResultDTO对象
	 * @param message 消息内容
	 * @param extLinks 外部链接列表
	 */
	public AiMessageResultDTO(String message, List<ExtLink> extLinks) {
		this.message = message;
		this.extLinks = extLinks;
	}

	/**
	 * 扩展链接内部类
	 * <p>
	 * 用于封装外部资源的详细信息，包括名称、URL和相关性距离
	 */
	@Data
	@AllArgsConstructor
	public static class ExtLink {

		/**
		 * 资源名称
		 * <p>
		 * 外部资源的显示名称或标题
		 */
		private String name;

		/**
		 * 资源链接
		 * <p>
		 * 外部资源的完整URL地址
		 */
		private String url;

		/**
		 * 相关性距离
		 * <p>
		 * 表示该资源与查询内容的相关性程度，值越小相关性越高
		 */
		private Float distance;

		@Override
		public boolean equals(Object o) {
			if (this == o)
				return true;
			if (!(o instanceof ExtLink extLink))
				return false;
			return Objects.equals(url, extLink.url);
		}

		@Override
		public int hashCode() {
			return Objects.hashCode(url);
		}

	}

	/**
	 * 工具信息内部类
	 * <p>
	 * 用于封装AI模型使用的工具调用信息
	 */
	@Data
	public static class ToolInfo {

		/**
		 * 工具名称
		 * <p>
		 * AI模型调用的工具名称
		 */
		private String name;

		/**
		 * 工具调用结果
		 * <p>
		 * 工具执行后的返回结果
		 */
		private String params;

	}

	/**
	 * 相似问题内部类
	 * <p>
	 * 用于封装推荐的相似问题
	 */
	@Data
	@AllArgsConstructor
	public static class SimilarQuestion {

		/**
		 * 问题文本（10-40字）
		 */
		private String text;

		/**
		 * 相似度得分（0-1，可选）
		 */
		private Float score;

		/**
		 * 无参构造方法
		 */
		public SimilarQuestion() {
		}

		/**
		 * 构造方法（仅文本）
		 * @param text 问题文本
		 */
		public SimilarQuestion(String text) {
			this.text = text;
			this.score = null;
		}

	}

	/**
	 * ACP Agent 执行信息内部类
	 * <p>
	 * 用于封装 Agent 执行过程中的状态信息
	 */
	@Data
	public static class AgentInfo {

		/** Agent 配置标识 */
		private String agentId;

		/** Agent 实现名称 */
		private String name;

		/** Agent 实现版本 */
		private String version;

		/**
		 * 执行阶段
		 * <p>
		 * 如 "LLM" 表示正在调用大模型
		 */
		private String phase;

		/**
		 * 进度百分比
		 * <p>
		 * 0-100 表示执行进度
		 */
		private Integer percent;

		/**
		 * 执行状态
		 * <p>
		 * 如 SUCCESS, FAILED
		 */
		private String status;

		/**
		 * 结束时间戳
		 * <p>
		 * 毫秒级时间戳
		 */
		private Long endTime;

		/**
		 * 执行耗时
		 * <p>
		 * 毫秒
		 */
		private Long durationMs;

		/**
		 * 错误信息
		 * <p>
		 * 执行失败时的错误描述
		 */
		private String error;

	}

	@Data
	public static class QuestionInfo {
		private String id;
		private String status;
		private List<Question> questions;
	}

	@Data
	public static class Question {
		private String header;
		private String question;
		private List<QuestionOption> options;
		private Boolean multiple;
		private Boolean custom;
	}

	@Data
	public static class QuestionOption {
		private String label;
		private String description;
	}

}
