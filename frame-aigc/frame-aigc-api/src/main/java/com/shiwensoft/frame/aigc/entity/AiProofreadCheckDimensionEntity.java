package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.FieldNameConstants;

import java.time.LocalDateTime;

/**
 * AI校对检查维度
 *
 * @author lucent
 * @date 2025-11-16 22:48:19
 */
@Data
@FieldNameConstants
@TableName("ai_proofread_check_dimension")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI校对检查维度")
public class AiProofreadCheckDimensionEntity extends Model<AiProofreadCheckDimensionEntity> {


    /**
     * id
     */
    @TableId(type = IdType.ASSIGN_ID)
    @Schema(description = "id")
    private Long id;

    /**
     * 维度唯一编码，如 TYPO, PUNCTUATION, IDEOLOGY_LEADER_ORDER
     */
    @Schema(description = "维度唯一编码，如 TYPO, PUNCTUATION, IDEOLOGY_LEADER_ORDER")
    private String code;

    /**
     * 中文名称，如：错别字、领导人排序
     */
    @Schema(description = "中文名称，如：错别字、领导人排序")
    private String name;

    /**
     * 所属大类，如 BASIC_QUALITY / IDEOLOGY / SAFETY
     */
    @Schema(description = "所属大类，如 BASIC_QUALITY / IDEOLOGY / SAFETY")
    private String category;

    /**
     * 父级维度编码，比如 语法错误 的父级是 BASIC_GRAMMAR
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    @Schema(description = "父级维度编码，比如 语法错误 的父级是 BASIC_GRAMMAR")
    private String parentCode;

    /**
     * 层级，1=一级（基础质量），2=二级（错别字）等
     */
    @TableField("dimension_level")
    @Schema(description = "层级，1=一级），2=二级 ，3=三级")
    private Integer dimensionLevel;

    /**
     * 该检查项的说明，给后台管理和日志用
     */
    @Schema(description = "该检查项的说明，给后台管理和日志用")
    private String description;

    /**
     * 是否默认启用
     */
    @Schema(description = "是否默认启用")
    private Integer defaultEnabled;

    /**
     * 排序
     */
    @Schema(description = "排序")
    private Integer sortOrder;

    /**
     * 1=启用 0=停用
     */
    @TableField("dimension_status")
    @Schema(description = "1=启用 0=停用")
    private String dimensionStatus;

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
