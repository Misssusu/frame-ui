package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文档最新审校轮次摘要。
 */
@Data
@AllArgsConstructor
@Schema(description = "文档最新审校轮次摘要")
public class AiProofreadLatestJobResponse {

	private Long jobId;

	private String jobStatus;

	private Integer roundNo;

	private LocalDateTime finishTime;

	private String error;

	private String processInfo;
}
