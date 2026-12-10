package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 手动录入QA数据传输对象
 * <p>
 * 用于客服模式下手动录入问答对
 *
 * @author frame
 * @date 2024-12-16
 */
@Data
@Schema(description = "手动录入QA")
public class ManualQaDTO {

	/**
	 * 知识库ID
	 */
	@NotNull(message = "知识库ID不能为空")
	@Schema(description = "知识库ID", requiredMode = Schema.RequiredMode.REQUIRED)
	private Long datasetId;

	/**
	 * 主问题
	 */
	@NotBlank(message = "分段问题不能为空")
	@Size(max = 500, message = "问题长度不能超过500字符")
	@Schema(description = "主问题", requiredMode = Schema.RequiredMode.REQUIRED)
	private String question;

	/**
	 * 标准答案
	 */
	@NotBlank(message = "分段答案不能为空")
	@Size(max = 5000, message = "答案长度不能超过5000字符")
	@Schema(description = "标准答案", requiredMode = Schema.RequiredMode.REQUIRED)
	private String answer;

	/**
	 * 答案附图URL列表
	 */
	@Schema(description = "答案附图")
	private List<String> images;

	/**
	 * 相似问法列表
	 */
	@Size(max = 100, message = "相似问法最多100个")
	@Schema(description = "相似问法列表")
	private List<String> similarQuestions;

}
