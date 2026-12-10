package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * Skill 元信息数据传输对象
 * <p>
 * 用于封装从 SKILL.md 文件解析出的技能配置信息，包括 YAML frontmatter 中的元数据和 Markdown 正文内容。
 * 该 DTO 作为技能上传解析流程中的中间载体，将解析结果传递给业务层进行持久化。
 *
 * @author frame
 * @date 2026-02-09
 */
@Data
@Schema(description = "Skill 元信息 DTO")
public class SkillMetadataDTO {

    @Schema(description = "技能名称")
    private String name;

    @Schema(description = "技能描述")
    private String description;

    @Schema(description = "禁止AI自动调用")
    private Boolean disableModelInvocation;

    @Schema(description = "允许用户调用")
    private Boolean userInvocable;

    @Schema(description = "允许使用的工具列表")
    private String allowedTools;

    @Schema(description = "指定使用的模型")
    private String model;

    @Schema(description = "上下文类型")
    private String context;

    @Schema(description = "子代理类型")
    private String agent;

    @Schema(description = "参数提示")
    private String argumentHint;

    @Schema(description = "Markdown 内容")
    private String markdownContent;

    @Schema(description = "原始文件内容")
    private String originContent;

}
