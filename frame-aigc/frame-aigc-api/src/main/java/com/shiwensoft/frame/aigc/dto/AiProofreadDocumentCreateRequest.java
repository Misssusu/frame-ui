package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 从编辑器正文创建审校工作区。
 */
@Data
@Schema(description = "审校文档工作区创建请求")
public class AiProofreadDocumentCreateRequest {

	@Schema(description = "文档名称")
	private String fileName;

	@Schema(description = "正文 HTML")
	private String htmlContent;

}
