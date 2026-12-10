package com.shiwensoft.frame.aigc.dto;

import cn.hutool.core.collection.CollUtil;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.experimental.FieldNameConstants;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 聊天消息数据传输对象
 * <p>
 * 封装了AI聊天交互中的消息数据，包括消息内容、会话信息、知识库配置等
 *
 * @author frame
 * @date 2024/3/20
 */
@Data
public class ChatMessageDTO implements Serializable {

	/**
	 * 模型引用
	 * <p>
	 * 平台别名（ai_model.name）或厂商原始模型名，为空时使用默认聊天模型
	 */
	private String modelName;

	/**
	 * 消息键值
	 * <p>
	 * 用于标识消息的唯一键值
	 */
	private Long messageKey;

	/**
	 * 租户ID
	 */
	private Long tenantId;

	/**
	 * 会话ID
	 * <p>
	 * 标识一次完整对话的唯一标识符
	 */
	private String conversationId;

	/**
	 * 内部会话标志
	 * <p>
	 * 标识是否为系统内部会话
	 */
	private boolean isInner;

	/**
	 * 访问密钥
	 * <p>
	 * 用于外部访问的认证密钥
	 */
	private String accessKey;

	/**
	 * 历史消息检索数量
	 * <p>
	 * 从知识库检索的历史消息条数，默认为3条
	 */
	private Integer retrieveSize = 3;

	/**
	 * 知识库ID
	 * <p>
	 * 关联的知识库唯一标识符
	 */
	private Long datasetId;

	/** 联合检索范围，与 datasetId 二选一；按传入顺序使用首库的回答配置。 */
	private List<Long> datasetIds;

	/**
	 * 校验客户端提交的单库或多库选择，不用于已恢复首库 ID 的内部消息。
	 * <p>
	 * datasetIds 为 null 时，要求 datasetId 非 null，保留原有功能模式代码； datasetIds 非 null 时，要求
	 * datasetId 为 null，且列表非空、每个元素均为非 null 正整数。 重复 ID 允许提交，由消息保存流程去重；空列表不等同于未指定列表。
	 * @return 恰好指定一种有效选择时为 true，否则为 false
	 */
	@JsonIgnore
	@AssertTrue(message = "请指定 datasetId 或非空的正整数 datasetIds 列表，不能同时指定")
	public boolean isDatasetSelectionValid() {
		return datasetIds == null ? datasetId != null : datasetId == null && CollUtil.isNotEmpty(datasetIds)
				&& datasetIds.stream().allMatch(id -> id != null && id > 0);
	}

	/**
	 * 消息内容
	 * <p>
	 * 用户输入的聊天消息文本内容
	 */
	@NotBlank
	private String content;

	/**
	 * 扩展详情
	 * <p>
	 * 包含功能调用、文件上传等扩展信息 示例: { "funcName": "查询", "table": { "dsName": "mysql",
	 * "tableNames": ["user"] } }
	 */
	private ExtDetails extDetails = new ExtDetails();

	/**
	 * 网络搜索开关
	 * <p>
	 * 是否启用网络搜索功能
	 */
	private boolean websearch;

	@Data
	@FieldNameConstants
	public static class ExtDetails implements Serializable {

		/** 服务端保存的联合检索范围，提交时由顶层 datasetIds 覆盖。 */
		private List<Long> datasetIds;

		/**
		 * 用户ID
		 * <p>
		 * 当前聊天用户的唯一标识，用于长期记忆等用户维度能力的数据隔离与召回
		 */
		private Long userId;

		/**
		 * 可信内部调用方在本次聊天开始时提供的角色ID快照。
		 * <p>
		 * 该字段只由服务端写入内部会话记录，不接受客户端输入，也不输出给客户端。
		 */
		@JsonIgnore
		private List<Long> roleIds;

		/** 可信内部调用的四维身份快照，不接受客户端输入。 */
		@JsonIgnore
		private VisibilitySubject visibilitySubject;

		/**
		 * 消息来源通道
		 * <p>
		 * 用于区分 Web、iLink 等不同协议入口的差异化展示能力
		 */
		private String channel;

		/**
		 * 功能名称
		 * <p>
		 * 调用的功能或工具名称
		 */
		private String funcName;

		/**
		 * 数据ID
		 * <p>
		 * 关联的数据记录标识符
		 */
		private Long dataId;

		/**
		 * 访问令牌
		 * <p>
		 * 用户认证的访问令牌
		 */
		private String accessToken;

		/**
		 * 租户ID
		 * <p>
		 * 多租户系统中的租户标识符
		 */
		private Long tenantId;

		/**
		 * 文件列表
		 * <p>
		 * 上传的文件信息列表
		 */
		private List<FileDTO> files = new ArrayList();

		/**
		 * 图像列表
		 * <p>
		 * 上传的图像文件列表
		 */
		private List<FileDTO> images = new ArrayList();

		/**
		 * MCP标识
		 * <p>
		 * Model Context Protocol的标识符
		 */
		private String mcpId;

		/**
		 * Skill标识
		 * <p>
		 * AI技能的唯一标识符
		 */
		private String skillId;

		/**
		 * 图表类型
		 * <p>
		 * 生成的图表类型（如：柱状图、折线图等）
		 */
		private String chartType;

		/**
		 * 图表ID
		 * <p>
		 * 生成的图表唯一标识符
		 */
		private String chartId;

		/**
		 * 表格结果模式
		 * <p>
		 * 用于 AI Flow 问数节点，只返回查询表格，禁用图表生成和推荐问题。
		 */
		private Boolean tableOnly;

		/**
		 * 当前调用方是否请求 RAG 执行溯源。
		 * <p>
		 * 仅当知识库配置同时开启时生效。
		 * </p>
		 */
		private Boolean ragTraceRequested;

	}

	@Data
	public static class Table implements Serializable {

		/**
		 * 数据源名称
		 * <p>
		 * 数据库或数据源的名称
		 */
		String dsName;

		/**
		 * 表名数组
		 * <p>
		 * 需要查询的数据表名称列表
		 */
		String[] tableNames;

	}

	/**
	 * 文件数据传输对象
	 * <p>
	 * 封装文件的基本信息
	 *
	 * @author frame
	 * @date 2025/03/20
	 */
	@Data
	public static class FileDTO implements Serializable {

		/**
		 * 文件名称
		 * <p>
		 * 文件服务中的存储名称
		 */
		private String name;

		/**
		 * 用户上传时的原始文件名
		 */
		private String originalName;

		/**
		 * 文件URL
		 * <p>
		 * 文件的访问地址
		 */
		private String url;

		/**
		 * 客户端声明的文件大小（字节）
		 * <p>
		 * 仅用于提前校验，后端仍会以实际下载大小为准。
		 */
		private Long size;

	}

}
