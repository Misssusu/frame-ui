package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * AI校对任务
 *
 * @author lucent
 * @date 2025-11-17 11:15:52
 */
@Data
@TenantTable
@TableName("ai_proofread_check_job")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI校对任务")
public class AiProofreadCheckJobEntity extends Model<AiProofreadCheckJobEntity> {


    /**
     * id
     */
    @TableId(type = IdType.ASSIGN_ID)
    @Schema(description = "id")
    private Long id;

    /**
     * 文件名称(用作任务名称)
     */
    @Schema(description = "文件名称(用作任务名称)")
    private String fileName;

	/**
	 * 文档工作区 ID，旧任务可为空
	 */
	@Schema(description = "文档工作区 ID")
	private Long documentId;

	/**
	 * 文档内轮次序号，旧任务可为空
	 */
	@Schema(description = "文档内轮次序号")
	private Integer roundNo;

	/**
	 * 本轮检查维度 JSON 快照
	 */
	@Schema(description = "本轮检查维度 JSON 快照")
	private String dimensionConfig;

    /**
     * 文件内容
     */
    @TableField(exist = false)
    @Schema(description = "文件内容")
    private String fileContent;

    /**
     * 状态(1进行中，2已完成，3任务错误)
     */
    @TableField("job_status")
    @Schema(description = "状态(1进行中，2已完成，3任务错误)")
    private String jobStatus;

    /**
     * 完成时间
     */
    @Schema(description = "完成时间")
    private LocalDateTime finishTime;

    /**
     * 任务错误信息
     */
    @Schema(description = "任务错误信息")
    private String error;

    /**
     * 当前处理进度
     */
    @TableField("process_info")
    @Schema(description = "进度")
    private String processInfo;

    /**
     * 删除标记，0未删除，1已删除
     */
    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    @Schema(description = "删除标记，0未删除，1已删除")
    private String delFlag;

    /**
     * 创建时间
     */
    @TableField(fill = FieldFill.INSERT)
    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

    /**
     * 创建者
     */
    @TableField(fill = FieldFill.INSERT)
    @Schema(description = "创建者")
    private String createBy;

    /**
     * 修改人
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    @Schema(description = "修改人")
    private String updateBy;

    /**
     * 租户ID
     */
    @Schema(description = "租户ID")
    private Long tenantId;

}
