package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.FieldNameConstants;

import java.time.LocalDateTime;

/**
 * AI提示词版本历史
 *
 * @author frame
 * @date 2025-12-13
 */
@Data
@TableName("ai_prompt_history")
@EqualsAndHashCode(callSuper = true)
@FieldNameConstants
@Schema(description = "AI提示词版本历史")
public class AiPromptHistoryEntity extends Model<AiPromptHistoryEntity> {

    /**
     * 主键ID
     */
    @TableId(type = IdType.ASSIGN_ID)
    @Schema(description = "主键ID")
    private Long id;

    /**
     * 模板ID（关联ai_prompt_template.id）
     */
    @Schema(description = "模板ID")
    private Long templateId;

    /**
     * 提示词编码
     */
    @Schema(description = "提示词编码")
    @TableField("history_code")
    private String code;

    /**
     * 历史版本内容
     */
    @Schema(description = "历史版本内容")
    @TableField("history_content")
    private String content;

    /**
     * 版本号
     */
    @Schema(description = "版本号")
    @TableField("history_version")
    private Integer version;

    /**
     * 变更类型（CREATE/UPDATE/ROLLBACK）
     */
    @Schema(description = "变更类型（CREATE/UPDATE/ROLLBACK）")
    private String changeType;

    /**
     * 变更说明
     */
    @Schema(description = "变更说明")
    private String changeDescription;

    /**
     * 租户ID
     */
    @Schema(description = "租户ID")
    private Long tenantId;

    /**
     * 变更人
     */
    @Schema(description = "变更人")
    @TableField(fill = FieldFill.INSERT)
    private String createBy;

    /**
     * 变更时间
     */
    @Schema(description = "变更时间")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
