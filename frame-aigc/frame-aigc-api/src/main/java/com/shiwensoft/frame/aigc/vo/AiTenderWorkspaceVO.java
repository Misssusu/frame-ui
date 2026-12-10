package com.shiwensoft.frame.aigc.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * AI 标书工作台信息
 *
 * @author pig
 * @date 2026-07-26
 */
@Data
@Schema(description = "AI 标书工作台信息")
public class AiTenderWorkspaceVO {

	/** 项目信息 */
	@Schema(description = "项目信息")
	private AiTenderProjectVO project;

	/** 招标源文件 */
	@Schema(description = "招标源文件")
	private AiTenderSourceVO source;

	/** 招标要求条目 */
	@Schema(description = "招标要求条目")
	private List<AiTenderItemVO> items;

	/** 标书章节树 */
	@Schema(description = "标书章节树")
	private List<AiTenderSectionVO> sections;

	/** 最近一次运行记录 */
	@Schema(description = "最近一次运行记录")
	private AiTenderRunVO latestRun;

	/** 项目引用资料 */
	@Schema(description = "项目引用资料")
	private List<AiTenderReferenceVO> references;

	/** 当前可用的标书信息图 */
	@Schema(description = "当前可用的标书信息图")
	private List<AiTenderVisualVO> visuals;

	/** 项目创建时引用资料处理警告，不持久化 */
	@Schema(description = "项目创建时引用资料处理警告，仅在本次创建响应中返回")
	private String referenceWarning;

}
