package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 单个审校命中处理状态。
 */
@Data
@Schema(description = "单个审校命中处理状态")
public class AiProofreadResultStateRequest {

	private Long resultId;

	@Schema(description = "PENDING、APPLIED、IGNORED、MANUAL 或 AFFECTED")
	private String handleStatus;

	@Schema(description = "当前工作副本中的块内起始 UTF-16 偏移")
	private Integer startOffset;

	@Schema(description = "当前工作副本中的块内结束 UTF-16 偏移")
	private Integer endOffset;
}
