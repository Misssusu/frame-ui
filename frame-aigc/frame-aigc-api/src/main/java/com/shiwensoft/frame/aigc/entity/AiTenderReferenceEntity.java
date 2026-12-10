package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.aigc.enums.AiTenderReferenceStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderReferenceTypeEnum;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * AI 标书引用资料。
 */
@Data
@TenantTable
@TableName("ai_tender_reference")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI 标书引用资料")
public class AiTenderReferenceEntity extends Model<AiTenderReferenceEntity> {

	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "引用资料 ID")
	private Long id;

	@Schema(description = "项目 ID")
	private Long projectId;

	@Schema(description = "引用资料类型")
	private AiTenderReferenceTypeEnum referenceType;

	@Schema(description = "知识库 ID")
	private Long datasetId;

	@Schema(description = "知识库名称快照，仅用于界面显示")
	private String datasetName;

	@Schema(description = "文件名称")
	private String fileName;

	@Schema(description = "对象存储文件名")
	private String storageName;

	@Schema(description = "文件地址")
	private String fileUrl;

	@Schema(description = "文件哈希")
	private String fileHash;

	@Schema(description = "文件扩展名")
	private String fileExtension;

	@Schema(description = "文件内容类型")
	private String contentType;

	@Schema(description = "文件大小")
	private Long fileSize;

	@Schema(description = "处理状态")
	private AiTenderReferenceStatusEnum status;

	@Schema(description = "内部失败原因")
	private String errorMessage;

	@Schema(description = "租户 ID")
	private Long tenantId;

	@TableField(fill = FieldFill.INSERT)
	private String createBy;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	private String updateBy;

	@TableField(fill = FieldFill.INSERT)
	private LocalDateTime createTime;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	private LocalDateTime updateTime;

	@TableLogic
	@TableField(fill = FieldFill.INSERT)
	private String delFlag;

}
