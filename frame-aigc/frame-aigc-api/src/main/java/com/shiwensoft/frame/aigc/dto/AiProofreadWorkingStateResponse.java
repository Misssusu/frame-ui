package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审校工作状态保存响应。
 */
@Data
@AllArgsConstructor
@Schema(description = "审校工作状态保存响应")
public class AiProofreadWorkingStateResponse {

	private String workingHtml;

	private LocalDateTime savedAt;
}
