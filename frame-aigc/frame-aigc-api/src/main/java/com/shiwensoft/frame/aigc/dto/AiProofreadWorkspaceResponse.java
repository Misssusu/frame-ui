package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 审校工作区响应。
 */
@Data
@AllArgsConstructor
@Schema(description = "审校工作区响应")
public class AiProofreadWorkspaceResponse {

	private Long documentId;

	private String fileName;

	private String workingHtml;

	@Schema(description = "是否存在可下载的原始文件")
	private boolean originalFileAvailable;

	private AiProofreadLatestJobResponse latestJob;

	@Schema(description = "当前应展示结果的最后成功轮次 ID")
	private Long displayJobId;
}
