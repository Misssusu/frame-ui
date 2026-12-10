package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * AI校对结果
 *
 * @author lucent
 * @date 2025-11-17 11:15:51
 */
@Data
@TenantTable
@TableName("ai_proofread_check_job_result")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI校对结果")
public class AiProofreadCheckJobResultEntity extends Model<AiProofreadCheckJobResultEntity> {


    /**
     * id
     */
    @TableId(type = IdType.ASSIGN_ID)
    @Schema(description = "id")
    private Long id;

    /**
     * 问题所属大类
     */
    @Schema(description = "问题所属大类")
    private String category;

    /**
     * 问题子类型
     */
    @TableField("issue_type")
    @Schema(description = "问题子类型")
    private String issueType;

    /**
     * 问题原文文本
     */
    @TableField("issue_text")
    @Schema(description = "问题原文文本")
    private String issueText;

    /**
     * 对问题的描述与原因分析
     */
    @Schema(description = "对问题的描述与原因分析")
    private String description;

    /**
     * 给出的修改或处理建议
     */
    @Schema(description = "给出的修改或处理建议")
    private String suggestion;

    /**
     * 修改为
     */
    @Schema(description = "修改为")
    private String changeTo;

	/**
	 * 稳定内容块 ID
	 */
	@Schema(description = "稳定内容块 ID")
	private String blockId;

	/**
	 * 内容块在正文中的顺序
	 */
	@Schema(description = "内容块在正文中的顺序")
	private Integer blockOrder;

	/**
	 * 命中在内容块文本内的起始 UTF-16 偏移
	 */
	@Schema(description = "块内起始 UTF-16 偏移")
	private Integer startOffset;

	/**
	 * 命中在内容块文本内的结束 UTF-16 偏移
	 */
	@Schema(description = "块内结束 UTF-16 偏移")
	private Integer endOffset;

	/**
	 * 命中前文校验信息
	 */
	@Schema(description = "命中前文")
	private String contextBefore;

	/**
	 * 命中后文校验信息
	 */
	@Schema(description = "命中后文")
	private String contextAfter;

	/**
	 * 锚点状态：LOCATED、UNRESOLVED
	 */
	@Schema(description = "锚点状态：LOCATED、UNRESOLVED")
	private String anchorStatus;

	/**
	 * 处理状态：PENDING、APPLIED、IGNORED、MANUAL、AFFECTED
	 */
	@Schema(description = "处理状态：PENDING、APPLIED、IGNORED、MANUAL、AFFECTED")
	private String handleStatus;

	/**
	 * 处理时间
	 */
	@TableField(updateStrategy = FieldStrategy.ALWAYS)
	@Schema(description = "处理时间")
	private LocalDateTime handledTime;

    /**
     * 校对任务id
     */
    @Schema(description = "校对任务id")
    private Long jobId;

	/**
	 * 删除标记，0 未删除，1 已删除
	 */
	@TableLogic
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "删除标记，0 未删除，1 已删除")
	private String delFlag;

    /**
     * 创建时间
     */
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
