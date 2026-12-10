package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * AI Skills 技能配置实体
 * <p>
 * 对应数据库表 ai_skills，存储 Claude Code Skills 的配置信息。
 * 每个技能包含名称、描述、调用权限、模型配置等元数据，以及技能指令的 Markdown 内容。
 * 支持多租户隔离，通过 skillEnabled 控制技能的启用状态。
 *
 * @author frame
 * @date 2026-02-09
 */
@Data
@TenantTable
@TableName("ai_skills")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI Skills配置表")
public class AiSkillsEntity extends Model<AiSkillsEntity> {

	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "主键ID")
	private Long skillId;

	@Schema(description = "技能名称")
	private String name;

	@Schema(description = "显示名称")
	private String displayName;

	@Schema(description = "技能描述")
	private String description;

	@Schema(description = "版本号")
	private String version;

	// YAML Frontmatter 字段
	@Schema(description = "禁止AI自动调用")
	private String disableModelInvocation;

	@Schema(description = "允许用户调用")
	private String userInvocable;

	@Schema(description = "允许使用的工具列表")
	private String allowedTools;

	@Schema(description = "指定使用的模型")
	private String model;

	@Schema(description = "上下文类型")
	private String contextType;

	@Schema(description = "子代理类型")
	private String agentType;

	@Schema(description = "参数提示")
	private String argumentHint;

	@Schema(description = "技能指令内容")
	private String skillContent;

	@Schema(description = "是否启用")
	private String skillEnabled;

	@Schema(description = "作用范围")
	private String skillScope;

    @Schema(description = "Shell模式（0：否，1：是）")
    private String shellModel;

	// 公共字段（自动填充）
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建人")
	private String createBy;

	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "更新人")
	private String updateBy;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "更新时间")
	private LocalDateTime updateTime;

	@TableLogic
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "删除标记")
	private String delFlag;

}
