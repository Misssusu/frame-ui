package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * AI Skills 支持文件实体
 * <p>
 * 对应数据库表 ai_skills_file，存储技能包中除 SKILL.md 外的附属文件。 这些文件可能包括示例代码、配置模板、资源文件等，与主技能记录通过 skillId
 * 关联。 文本附件直接保存，二进制附件使用 Base64 保存，通过 contentEncoding 区分。
 *
 * @author frame
 * @date 2026-02-09
 */
@Data
@TenantTable
@TableName("ai_skills_file")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI Skills支持文件表")
public class AiSkillsFileEntity extends Model<AiSkillsFileEntity> {

	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "主键ID")
	private Long fileId;

	@Schema(description = "关联的技能ID")
	private Long skillId;

	@Schema(description = "文件相对路径")
	private String filePath;

	@Schema(description = "文件名")
	private String fileName;

	@Schema(description = "文件类型")
	private String fileType;

	@Schema(description = "文件内容")
	private String fileContent;

	@Schema(description = "内容编码：utf8 或 base64，历史数据默认为 utf8")
	private String contentEncoding;

	@Schema(description = "文件大小")
	private Long fileSize;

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
