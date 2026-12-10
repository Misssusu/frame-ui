package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 校对维度请求
 */
@Data
@Schema(description = "AI校对维度配置")
public class AiProofreadDimensionRequest {

    /**
     * 维度编码
     */
    @Schema(description = "维度编码")
    private String code;

    /**
     * 维度名称
     */
    @Schema(description = "维度名称")
    private String name;

    /**
     * 是否启用
     */
    @Schema(description = "是否启用")
    private Boolean enabled;

    /**
     * 子维度
     */
    @Schema(description = "子维度")
    private List<AiProofreadDimensionRequest> children;
}
