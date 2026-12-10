package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 新建审校轮次请求。
 */
@Data
@Schema(description = "新建审校轮次请求")
public class AiProofreadRoundRequest {

	private List<AiProofreadDimensionRequest> dimensions;
}
