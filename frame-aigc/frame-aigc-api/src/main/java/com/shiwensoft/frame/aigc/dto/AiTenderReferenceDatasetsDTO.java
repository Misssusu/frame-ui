package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * AI 标书知识库引用保存参数。
 */
@Data
public class AiTenderReferenceDatasetsDTO {

	@NotNull
	@Size(max = 20)
	@Schema(description = "项目引用的知识库 ID 列表")
	private List<Long> datasetIds;

}
