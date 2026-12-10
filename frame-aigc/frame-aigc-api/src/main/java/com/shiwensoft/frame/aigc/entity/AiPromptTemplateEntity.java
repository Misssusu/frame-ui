package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.FieldNameConstants;

import java.time.LocalDateTime;

/**
 * AI提示词模板
 *
 * @author lucent
 * @date 2025-11-16 22:48:20
 */
@Data
@TableName("ai_prompt_template")
@EqualsAndHashCode(callSuper = true)
@FieldNameConstants
@Schema(description = "AI提示词模板")
public class AiPromptTemplateEntity extends Model<AiPromptTemplateEntity> {

    /**
     * id
     */
    @TableId(type = IdType.ASSIGN_ID)
    @Schema(description = "id")
    private Long id;

    /**
     * 模板编码
     */
    @Schema(description = "模板编码")
    @TableField("template_code")
    private String code;

    /**
     * 模板名称
     */
    @Schema(description = "模板名称")
    @TableField("template_name")
    private String name;

    /**
     * 模板内容
     */
    @Schema(description = "模板内容")
    @TableField("template_content")
    private String content;

    /**
     * 当前版本号
     */
    @Schema(description = "当前版本号")
    @TableField("template_version")
    private Integer version;

    /**
     * 状态（0-禁用 1-启用）
     */
    @Schema(description = "状态（0-禁用 1-启用）")
    @TableField("template_status")
    private String status;

    /**
     * 是否是系统内置
     */
    @Schema(description = "是否是系统内置")
    private String systemFlag;


    /**
     * 分类（RAG/SQL/OCR/MCP/PPT/OTHER）
     */
    @Schema(description = "分类（RAG/SQL/OCR/MCP/PPT/OTHER）")
    private String category;

    /**
     * 模板引擎类型（FREEMARKER/STRING_TEMPLATE）
     */
    @Schema(description = "模板引擎类型（FREEMARKER/STRING_TEMPLATE）")
    private String templateType;

    /**
     * 描述说明
     */
    @Schema(description = "描述说明")
    private String description;

    /**
     * 创建人
     */
    @Schema(description = "创建人")
    @TableField(fill = FieldFill.INSERT)
    private String createBy;

    /**
     * 创建时间
     */
    @Schema(description = "创建时间")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 修改人
     */
    @Schema(description = "修改人")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updateBy;

    /**
     * 修改时间
     */
    @Schema(description = "修改时间")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /**
     * 删除标记
     */
    @Schema(description = "删除标记")
    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    private String delFlag;

    /**
     * 变更说明（传输用，不映射到数据库）
     */
    @Schema(description = "变更说明")
    @TableField(exist = false)
    private String changeDescription;
}
