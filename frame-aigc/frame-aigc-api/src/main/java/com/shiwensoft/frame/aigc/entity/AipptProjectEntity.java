package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.aigc.enums.AipptContentStyleEnum;
import com.shiwensoft.frame.aigc.enums.AipptProjectStatusEnum;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.FieldNameConstants;

import java.time.LocalDateTime;

/**
 * AI 演示文稿项目
 *
 * @author pig
 * @date 2026-07-10
 */
@Data
@TenantTable
@TableName("ai_ppt_project")
@FieldNameConstants
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI 演示文稿项目")
public class AipptProjectEntity extends Model<AipptProjectEntity> {

	/** 项目ID */
	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "项目ID")
	private Long id;

	/** 项目所有者用户ID */
	@Schema(description = "项目所有者用户ID")
	private Long ownerId;

	/** 项目创建时的所属部门ID */
	@Schema(description = "项目所属部门ID")
	private Long deptId;

	/** 创建人显示名称 */
	@TableField(exist = false)
	@Schema(description = "创建人显示名称")
	private String creatorName;

	/** 所属部门显示名称 */
	@TableField(exist = false)
	@Schema(description = "所属部门显示名称")
	private String deptName;

	/** 项目标题 */
	@Schema(description = "项目标题")
	private String title;

	/** 封面地址 */
	@Schema(description = "封面地址")
	private String coverUrl;

	/** 项目状态 */
	@Schema(description = "项目状态")
	private AipptProjectStatusEnum status;

	/** 演示主题 */
	@Schema(description = "演示主题")
	private String topic;

	/** 补充说明 */
	@Schema(description = "补充说明")
	private String supplement;

	@Schema(description = "需求文件名称")
	private String requirementFileName;

	@Schema(description = "需求文件地址")
	private String requirementFileUrl;

	@Schema(description = "需求文件解析正文")
	private String requirementFileContent;

	/** 大纲内容（JSON） */
	@Schema(description = "大纲内容（JSON）")
	private String outlineContent;

	/** 幻灯片内容（JSON） */
	@Schema(description = "幻灯片内容（JSON）")
	private String slidesContent;

	/** ONLYOFFICE 当前 PPTX 文件地址 */
	@Schema(description = "ONLYOFFICE 当前 PPTX 文件地址")
	private String documentUrl;

	/** ONLYOFFICE 当前文档键 */
	@Schema(description = "ONLYOFFICE 当前文档键")
	private String documentKey;

	/** 内容语言 */
	@Schema(description = "内容语言（zh-CN、en）")
	private String language;

	/** 内容风格 */
	@Schema(description = "内容风格")
	private AipptContentStyleEnum contentStyle;

	/** 参考正文页数 */
	@TableField("page_count")
	@Schema(description = "参考正文页数")
	private Integer contentPageCount;

	/** 生成模型名称 */
	@Schema(description = "生成模型名称")
	private String modelName;

	/** 模板ID */
	@Schema(description = "模板ID")
	private Long templateId;

	/** 模板版本 */
	@Schema(description = "模板版本")
	private Integer templateVersion;

	/** 项目版本 */
	@Schema(description = "项目版本")
	private Integer projectVersion;

	/** 租户ID */
	@Schema(description = "租户ID")
	private Long tenantId;

	/** 创建人 */
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建人")
	private String createBy;

	/** 修改人 */
	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "修改人")
	private String updateBy;

	/** 创建时间 */
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

	/** 修改时间 */
	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "修改时间")
	private LocalDateTime updateTime;

	/** 删除标记 */
	@TableLogic
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "删除标记（0-正常，1-删除）")
	private String delFlag;

}
