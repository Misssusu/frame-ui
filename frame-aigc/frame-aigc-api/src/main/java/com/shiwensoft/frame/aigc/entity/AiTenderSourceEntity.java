package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.aigc.enums.AiTenderSourceTypeEnum;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.FieldNameConstants;

import java.time.LocalDateTime;

/**
 * AI 标书源文件
 *
 * @author pig
 * @date 2026-07-26
 */
@Data
@TenantTable
@TableName("ai_tender_source")
@FieldNameConstants
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI 标书源文件")
public class AiTenderSourceEntity extends Model<AiTenderSourceEntity> {

	/** 源文件ID */
	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "源文件ID")
	private Long id;

	/** 项目ID */
	@Schema(description = "项目ID")
	private Long projectId;

	/** 源文件类型 */
	@Schema(description = "源文件类型")
	private AiTenderSourceTypeEnum sourceType;

	/** 文件名称 */
	@Schema(description = "文件名称")
	private String fileName;

	/** 对象存储文件名 */
	@Schema(description = "对象存储文件名")
	private String storageName;

	/** 文件地址 */
	@Schema(description = "文件地址")
	private String fileUrl;

	/** 文件哈希值 */
	@Schema(description = "文件哈希值")
	private String fileHash;

	/** 文件扩展名 */
	@Schema(description = "文件扩展名")
	private String fileExtension;

	/** 文件内容类型 */
	@Schema(description = "文件内容类型")
	private String contentType;

	/** 文件大小（字节） */
	@Schema(description = "文件大小（字节）")
	private Long fileSize;

	/** 文件解析内容 */
	@Schema(description = "文件解析内容")
	private String parsedContent;

	/** 解析内容长度 */
	@Schema(description = "解析内容长度")
	private Integer contentLength;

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
