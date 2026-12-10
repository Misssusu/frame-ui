package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 审校工作状态保存请求。
 */
@Data
@Schema(description = "审校工作状态保存请求")
public class AiProofreadWorkingStateRequest {

	private String htmlContent;

	@Schema(description = "命中所属的当前展示轮次 ID")
	private Long currentJobId;

	private List<AiProofreadResultStateRequest> resultStates;
}
