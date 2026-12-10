package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * Skill 风控拦截结果数据传输对象
 * <p>
 * Skill 上传/新增/编辑时 LLM 安全检测命中越狱或挖矿风险后，
 * 作为 R.failed 的 data 返回给前端做结构化展示。
 *
 * @author frame
 * @since 2026/6/10
 */
@Data
@Schema(description = "Skill 风控拦截结果 DTO")
public class SkillRiskDTO {

    @Schema(description = "是否命中风险，固定为 true，前端以此识别风控拦截")
    private Boolean risky;

    @Schema(description = "风险原因，中文描述")
    private String reason;

    @Schema(description = "命中的原文片段，最多 5 条，每条截断至 200 字符")
    private List<String> matchedSegments;

}
