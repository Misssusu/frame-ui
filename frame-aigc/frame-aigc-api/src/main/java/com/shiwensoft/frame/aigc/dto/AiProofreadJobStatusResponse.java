package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 校对任务状态响应
 */
@Data
@AllArgsConstructor
@Schema(description = "AI校对任务状态")
public class AiProofreadJobStatusResponse {

    @Schema(description = "任务ID")
    private Long jobId;

    @Schema(description = "任务状态 1进行中 2完成 3失败")
    private String jobStatus;

    @Schema(description = "完成时间")
    private LocalDateTime finishTime;

    @Schema(description = "错误信息（仅失败时有值）")
    private String error;

    @Schema(description = "当前处理进度")
    private String processInfo;
}
