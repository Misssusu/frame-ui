package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 手动问答详情 DTO
 * <p>
 * 用于返回编辑时的问答详情数据
 *
 * @author frame
 */
@Data
@Schema(description = "手动问答详情")
public class ManualQaDetailDTO {

	/**
	 * 文档ID
	 */
	@Schema(description = "文档ID")
	private Long documentId;

	/**
	 * 知识库ID
	 */
	@Schema(description = "知识库ID")
	private Long datasetId;

	/**
	 * 主问题
	 */
	@Schema(description = "主问题")
	private String question;

	/**
	 * 标准答案
	 */
	@Schema(description = "标准答案")
	private String answer;

	/**
	 * 答案附图URL列表
	 */
	@Schema(description = "答案附图")
	private List<String> images;

	/**
	 * 相似问法列表
	 */
	@Schema(description = "相似问法列表")
	private List<String> similarQuestions;

}
