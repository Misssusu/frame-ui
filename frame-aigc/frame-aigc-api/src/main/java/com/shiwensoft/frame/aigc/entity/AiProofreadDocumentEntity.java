package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * AI 审校文档工作区。
 */
@Data
@TenantTable
@TableName("ai_proofread_document")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI 审校文档工作区")
public class AiProofreadDocumentEntity extends Model<AiProofreadDocumentEntity> {

	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "文档工作区 ID")
	private Long id;

	@Schema(description = "原始文件名")
	private String fileName;

	@Schema(description = "原始文件存储地址")
	private String originalFileUrl;

	@Schema(description = "原始文件内容类型")
	private String originalContentType;

	@Schema(description = "首次导入且只读保留的 HTML")
	private String originalHtml;

	@Schema(description = "当前工作副本 HTML")
	private String workingHtml;

	@TableLogic
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "删除标记，0 未删除，1 已删除")
	private String delFlag;

	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "更新时间")
	private LocalDateTime updateTime;

	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建人")
	private String createBy;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "修改人")
	private String updateBy;

	@Schema(description = "租户 ID")
	private Long tenantId;
}
