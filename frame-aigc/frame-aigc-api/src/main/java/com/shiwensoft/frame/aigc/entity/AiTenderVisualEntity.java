package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.aigc.enums.AiTenderVisualStatusEnum;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * AI 标书章节信息图。
 */
@Data
@TenantTable
@TableName("ai_tender_visual")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI 标书章节信息图")
public class AiTenderVisualEntity extends Model<AiTenderVisualEntity> {

	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "信息图 ID")
	private Long id;

	@Schema(description = "项目 ID")
	private Long projectId;

	@Schema(description = "章节 ID")
	private Long sectionId;

	@Schema(description = "生成信息图时的章节正文版本")
	private Integer sectionContentVersion;

	@Schema(description = "信息图标题")
	private String title;

	@Schema(description = "生成信息图的原因")
	private String reason;

	@Schema(description = "信息图插入位置的段落锚点")
	private String anchorText;

	@Schema(description = "AntV Infographic 语法")
	private String syntax;

	@Schema(description = "渲染后的 PNG 地址")
	private String imageUrl;

	@Schema(description = "渲染后的 PNG 内容摘要")
	private String imageHash;

	@Schema(description = "信息图状态")
	private AiTenderVisualStatusEnum status;

	@Schema(description = "处理失败原因")
	private String errorMessage;

	@Schema(description = "租户 ID")
	private Long tenantId;

	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建人")
	private String createBy;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "更新人")
	private String updateBy;

	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "更新时间")
	private LocalDateTime updateTime;

	@TableLogic
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "逻辑删除标记")
	private String delFlag;

}
