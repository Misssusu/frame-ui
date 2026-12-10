package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.aigc.enums.AiTenderSectionTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderWriteStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * AI 标书章节信息
 *
 * @author pig
 * @date 2026-07-26
 */
@Data
@Schema(description = "AI 标书章节信息")
public class AiTenderSectionVO {

	/** 章节ID */
	@Schema(description = "章节ID")
	private Long id;

	/** 项目ID */
	@Schema(description = "项目ID")
	private Long projectId;

	/** 父章节ID */
	@Schema(description = "父章节ID")
	private Long parentId;

	/** 来源条目ID */
	@Schema(description = "来源条目ID")
	private Long sourceItemId;

	/** 章节编号 */
	@Schema(description = "章节编号")
	private String sectionNo;

	/** 章节标题 */
	@Schema(description = "章节标题")
	private String title;

	/** 章节类型 */
	@Schema(description = "章节类型")
	private AiTenderSectionTypeEnum sectionType;

	/** 章节层级 */
	@Schema(description = "章节层级")
	private Integer level;

	/** 排序值 */
	@Schema(description = "排序值")
	private Integer sortOrder;

	/** 撰写规划JSON */
	@Schema(description = "撰写规划JSON")
	private String planJson;

	/** 章节正文Markdown */
	@Schema(description = "章节正文Markdown")
	private String contentMd;

	/** 撰写状态 */
	@Schema(description = "撰写状态")
	private AiTenderWriteStatusEnum writeStatus;

	/** 内容版本 */
	@Schema(description = "内容版本")
	private Integer contentVersion;

	/** 最近一次运行ID */
	@Schema(description = "最近一次运行ID")
	private Long lastRunId;

	/** 创建人 */
	@Schema(description = "创建人")
	private String createBy;

	/** 修改人 */
	@Schema(description = "修改人")
	private String updateBy;

	/** 创建时间 */
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

	/** 修改时间 */
	@Schema(description = "修改时间")
	private LocalDateTime updateTime;

	/** 子章节 */
	@Schema(description = "子章节")
	private List<AiTenderSectionVO> children;

}
