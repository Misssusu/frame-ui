package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * AI校对-领导人相关
 *
 * @author lucent
 * @date 2025-11-19 09:19:39
 */
@Data
@TableName("ai_proofread_check_leader")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI校对-领导人相关")
public class AiProofreadCheckLeaderEntity extends Model<AiProofreadCheckLeaderEntity> {


    /**
     * id
     */
    @TableId(type = IdType.ASSIGN_ID)
    @Schema(description = "id")
    private Long id;

    /**
     * 姓名
     */
    @Schema(description = "姓名")
    private String name;

    /**
     * 职务(多个用逗号间隔)
     */
    @TableField("leader_position")
    @Schema(description = "职务(多个用逗号间隔)")
    private String leaderPosition;

    /**
     * 排序(越大越靠前)
     */
    @TableField("leader_sort")
    @Schema(description = "排序(越大越靠前)")
    private Integer leaderSort;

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

}
