package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * AI校对提示块
 *
 * @author lucent
 * @date 2025-11-16 22:48:18
 */
@Data
@TableName("ai_proofread_prompt_block")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI校对提示块")
public class AiProofreadPromptBlockEntity extends Model<AiProofreadPromptBlockEntity> {


    /**
     * id
     */
    @TableId(type = IdType.ASSIGN_ID)
    @Schema(description = "id")
    private Long id;

    /**
     * 关联 check_dimension.code
     */
    @Schema(description = "关联 check_dimension.code")
    private String dimensionCode;

    /**
     * 该维度对应的提示词片段
     */
    @TableField("prompt_content")
    @Schema(description = "该维度对应的提示词片段")
    private String promptContent;

    /**
     * 1=启用 0=停用
     */
    @TableField("block_status")
    @Schema(description = "1=启用 0=停用")
    private String blockStatus;

    /**
     * 提示词版本号，从1开始递增
     */
    @TableField("block_version")
    @Schema(description = "提示词版本号，从1开始递增")
    private Integer blockVersion;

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
     * 创建人
     */
    @TableField(fill = FieldFill.INSERT)
    @Schema(description = "创建人")
    private String createBy;

    /**
     * 修改人
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    @Schema(description = "修改人")
    private String updateBy;

}
