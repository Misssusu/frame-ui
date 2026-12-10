package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * AI校对请求
 */
@Data
@Schema(description = "AI校对任务请求")
public class AiProofreadCheckRequest {

    /**
     * 文件名称
     */
    @Schema(description = "文件名称")
    private String fileName;

    /**
     * markdown 内容
     */
    @Schema(description = "文件内容")
    private String fileContent;

    /**
     * html 内容
     */
    @Schema(description = "渲染后的 HTML 内容")
    private String htmlContent;

    /**
     * 维度列表
     */
    @Schema(description = "检查维度配置")
    private List<AiProofreadDimensionRequest> dimensions;
}
