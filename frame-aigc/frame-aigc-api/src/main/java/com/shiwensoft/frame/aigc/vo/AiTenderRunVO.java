package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.aigc.enums.AiTenderRunStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderRunTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 标书运行状态。
 */
@Data
@Schema(description = "AI 标书运行状态")
public class AiTenderRunVO {

	/** 运行 ID */
	@Schema(description = "运行 ID")
	private Long runId;

	/** 项目 ID */
	@Schema(description = "项目 ID")
	private Long projectId;

	/** 章节 ID */
	@Schema(description = "章节 ID")
	private Long sectionId;

	/** 运行类型 */
	@Schema(description = "运行类型")
	private AiTenderRunTypeEnum runType;

	/** 运行状态 */
	@Schema(description = "运行状态")
	private AiTenderRunStatusEnum status;

	/** 运行进度 */
	@Schema(description = "运行进度，范围为 0 至 100")
	private Integer progress;

	/** 生成模型名称 */
	@Schema(description = "生成模型名称")
	private String modelName;

	/** 失败原因 */
	@Schema(description = "失败原因")
	private String errorMessage;

	/** 开始时间 */
	@Schema(description = "开始时间")
	private LocalDateTime startTime;

	/** 结束时间 */
	@Schema(description = "结束时间")
	private LocalDateTime endTime;

	/** 执行耗时 */
	@Schema(description = "执行耗时，单位为毫秒")
	private Long durationMs;

	/** 创建时间 */
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

}
