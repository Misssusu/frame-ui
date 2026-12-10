package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 审校文档导入响应。
 */
@Data
@AllArgsConstructor
@Schema(description = "审校文档导入响应")
public class AiProofreadDocumentImportResponse {

	@Schema(description = "文档工作区 ID")
	private Long documentId;

	@Schema(description = "文件名")
	private String fileName;

	@Schema(description = "带稳定内容块标识的工作副本 HTML")
	private String workingHtml;
}
