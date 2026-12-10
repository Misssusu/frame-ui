package com.shiwensoft.frame.aigc.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * AI 问数数据报告展示对象，不暴露内部素材快照与正文。
 */
@Data
@Schema(description = "AI问数数据报告")
public class AiDataReportVO {

	@Schema(description = "报告ID")
	private Long reportId;

	@Schema(description = "AI问数数据集ID")
	private Long dataId;

	@Schema(description = "数据集名称")
	private String datasetName;

	@Schema(description = "报告标题")
	private String title;

	@Schema(description = "补充要求")
	private String requirementText;

	@Schema(description = "主题编码")
	private String themeCode;

	@Schema(description = "生成状态，见 AiDataReportStatusEnums")
	private String generationStatus;

	@Schema(description = "失败原因")
	private String errorMessage;

	@Schema(description = "是否已有正文")
	private Boolean hasContent;

	@Schema(description = "选中问数结果ID列表")
	private List<Long> recordIds;

	@Schema(description = "匿名分享开关，YesNoEnum 0/1")
	private String shareEnabled;

	@Schema(description = "匿名分享路径")
	private String sharePath;

	@Schema(description = "生成完成时间")
	private LocalDateTime generatedTime;

	@Schema(description = "创建时间")
	private LocalDateTime createTime;

	@Schema(description = "更新时间")
	private LocalDateTime updateTime;
}
