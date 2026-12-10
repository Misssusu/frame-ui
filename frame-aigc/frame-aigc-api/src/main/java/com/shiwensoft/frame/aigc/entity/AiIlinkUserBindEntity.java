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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.FieldNameConstants;

import java.time.LocalDateTime;

/**
 * iLink 用户绑定。
 *
 * @author frame
 * @date 2026/06/16
 */
@Data
@TenantTable
@TableName("ai_ilink_user_bind")
@FieldNameConstants
@EqualsAndHashCode(callSuper = true)
@Schema(description = "iLink 用户绑定")
public class AiIlinkUserBindEntity extends Model<AiIlinkUserBindEntity> {

    @TableId(type = IdType.ASSIGN_ID)
    @Schema(description = "主键")
    private Long id;

    @Schema(description = "租户ID")
    private Long tenantId;

    @Schema(description = "iLink Bot ID")
    @TableField("bot_id")
    private String botId;

    @Schema(description = "iLink Bot Token")
    @TableField("bot_token")
    private String botToken;

    @Schema(description = "iLink 登录用户ID")
    @TableField("bot_user_id")
    private String botUserId;

    @Schema(description = "iLink Base URL")
    @TableField("base_url")
    private String baseUrl;

    @Schema(description = "iLink 用户ID")
    @TableField("ilink_user_id")
    private String ilinkUserId;

    @NotNull
    @Schema(description = "PIGX 用户ID")
    private Long userId;

    @NotBlank
    @Schema(description = "PIGX 用户名")
    private String username;

    @NotNull
    @Schema(description = "默认知识库ID")
    private Long defaultDatasetId;

    @Schema(description = "绑定场景值")
    @TableField("bind_scene")
    private String bindScene;

    @Schema(description = "用户绑定状态")
    @TableField("bind_status")
    private String bindStatus;

    @Schema(description = "Bot登录状态")
    @TableField("bot_login_status")
    private String botLoginStatus;

    @Schema(description = "iLink轮询游标")
    @TableField("poll_cursor")
    private String pollCursor;

    @Schema(description = "最近会话上下文")
    @TableField("latest_context_token")
    private String latestContextToken;

    @Schema(description = "最近消息ID")
    @TableField("last_message_id")
    private Long lastMessageId;

    @Schema(description = "最近消息时间")
    @TableField("last_message_time")
    private LocalDateTime lastMessageTime;

    @Schema(description = "绑定过期时间")
    @TableField("bind_expire_time")
    private LocalDateTime bindExpireTime;

    @Schema(description = "Bot登录时间")
    @TableField("login_time")
    private LocalDateTime loginTime;

    @Schema(description = "是否启用")
    private String enabled;

    @Schema(description = "备注")
    private String remark;

    @TableField(fill = FieldFill.INSERT)
    @Schema(description = "创建人")
    private String createBy;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    @Schema(description = "修改人")
    private String updateBy;

    @TableField(fill = FieldFill.INSERT)
    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    @Schema(description = "修改时间")
    private LocalDateTime updateTime;

    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    @Schema(description = "删除标记")
    private String delFlag;

}
