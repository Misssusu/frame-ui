package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * API接口Skills表
 * 用于存储用户编辑的接口和参数描述，覆盖Swagger原始描述
 *
 * @author frame
 * @date 2026-03-23
 */
@Data
@TableName("ai_api_skills")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "API接口Skills表")
public class AiApiSkills extends Model<AiApiSkills> {

    /**
     * 主键
     */
    @TableId(type = IdType.ASSIGN_ID)
    @Schema(description = "主键")
    private Long id;

    /**
     * HTTP方法（GET/POST/PUT/DELETE/PATCH）
     */
    @Schema(description = "HTTP方法")
    private String method;

    /**
     * 接口路径（如 /admin/user/page）
     */
    @Schema(description = "接口路径")
    private String path;

    /**
     * 用户编辑的接口描述（覆盖Swagger原始summary）
     */
    @Schema(description = "接口描述")
    private String apiSummary;

    /**
     * 参数描述JSON，格式：{"query.current":"当前页码","body.user.name":"用户姓名"}
     */
    @Schema(description = "参数描述JSON")
    private String paramDescriptions;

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
     * 更新人
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    @Schema(description = "更新人")
    private String updateBy;

    /**
     * 删除标记
     */
    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    @Schema(description = "删除标记")
    private String delFlag;

    /**
     * 租户ID
     */
    @Schema(description = "租户ID")
    private Long tenantId;

}
