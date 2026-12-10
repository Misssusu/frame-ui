package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.FieldNameConstants;

import java.time.LocalDateTime;

/**
 * AI 演示文稿平台模板
 *
 * @author pig
 * @date 2026-07-10
 */
@Data
@TableName("ai_ppt_template")
@FieldNameConstants
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI 演示文稿平台模板")
public class AipptTemplateEntity extends Model<AipptTemplateEntity> {

	/** 模板ID */
	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "模板ID")
	private Long id;

	/** 模板名称 */
	@Schema(description = "模板名称")
	private String name;

	/** 模板编码 */
	@Schema(description = "模板编码")
	private String code;

	/** 封面地址 */
	@Schema(description = "封面地址")
	private String coverUrl;

	/** 模板文件地址 */
	@Schema(description = "模板文件地址")
	private String fileUrl;

	/** 模板版本 */
	@Schema(description = "模板版本")
	private Integer templateVersion;

	/** 版式数量 */
	@Schema(description = "版式数量")
	private Integer layoutCount;

	/** 模板文件校验值 */
	@Schema(description = "模板文件校验值")
	private String checksum;

	/** 版式清单 JSON */
	@Schema(description = "版式清单JSON")
	private String manifestJson;

	/** 状态 */
	@Schema(description = "状态（0-停用，1-启用）")
	private String status;

	/** 排序值 */
	@Schema(description = "排序值")
	private Integer sortOrder;

	/** 模板描述 */
	@Schema(description = "模板描述")
	private String description;

	/** 是否内置 */
	@Schema(description = "是否内置（0-否，1-是）")
	private String builtIn;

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
