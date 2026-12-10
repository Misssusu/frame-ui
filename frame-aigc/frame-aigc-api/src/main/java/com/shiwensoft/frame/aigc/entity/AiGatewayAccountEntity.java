package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * AI 网关租户或用户账户。
 *
 * @author frame
 * @date 2026/08/15
 */
@Data
@TenantTable
@TableName(value = "ai_gateway_account", autoResultMap = true)
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI 网关账户")
public class AiGatewayAccountEntity extends Model<AiGatewayAccountEntity> {

	/**
	 * 账户主键
	 */
	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "账户ID")
	private Long id;

	/**
	 * 账户类型：TENANT 租户默认策略，USER 用户账户
	 */
	@Schema(description = "账户类型：TENANT/USER")
	private String accountType;

	/**
	 * 账户主体用户名；租户策略使用固定名称
	 */
	@Schema(description = "账户主体用户名")
	private String username;

	/**
	 * 部门快照
	 */
	@Schema(description = "部门ID快照")
	private Long deptId;

	/**
	 * 启用状态，YesNoEnum 编码
	 */
	@Schema(description = "状态：1启用，0停用")
	private String status;

	/**
	 * 日 Token 上限，null 表示不限或继承
	 */
	@TableField(exist = false)
	@Schema(description = "日Token上限，null 不限")
	private Long dailyTokenLimit;

	@TableField(exist = false)
	@Schema(description = "当前日窗口起点")
	private LocalDate dailyWindowStart;

	@TableField(exist = false)
	@Schema(description = "当前日已用Token")
	private Long dailyUsedTokens;

	@TableField(exist = false)
	@Schema(description = "当前日预占Token")
	private Long dailyReservedTokens;

	@TableField(exist = false)
	@Schema(description = "当前日已发送预警级别")
	private Integer dailyAlertLevel;

	@TableField(exist = false)
	@Schema(description = "永久Token上限，null 不限")
	private Long totalTokenLimit;

	@TableField(exist = false)
	@Schema(description = "永久已用Token")
	private Long totalUsedTokens;

	@TableField(exist = false)
	@Schema(description = "永久预占Token")
	private Long totalReservedTokens;

	@TableField(exist = false)
	@Schema(description = "永久额度已发送预警级别")
	private Integer totalAlertLevel;

	@TableField(updateStrategy = FieldStrategy.ALWAYS)
	@Schema(description = "RPM限制，null 不限或继承")
	private Integer rpmLimit;

	@TableField(updateStrategy = FieldStrategy.ALWAYS)
	@Schema(description = "TPM限制，null 不限或继承")
	private Long tpmLimit;

	@TableField(updateStrategy = FieldStrategy.ALWAYS)
	@Schema(description = "并发限制，null 不限或继承")
	private Integer concurrencyLimit;

	/**
	 * 租户默认策略允许的来源 IP，每行一条；blank 表示全部来源
	 */
	@TableField(updateStrategy = FieldStrategy.ALWAYS)
	@Schema(description = "允许的来源IP规则，每行一条；blank 表示全部来源")
	private String allowedIps;

	/** 仅 TENANT 账户可配置，所有用户统一执行，不受聊天风控总开关影响。 */
	@Schema(description = "租户网关脱敏开关，默认关闭")
	private Boolean gatewayMaskingEnabled = false;

	/** 仅 TENANT 账户保存，空词表仍使用内置脱敏规则。 */
	@TableField(typeHandler = JacksonTypeHandler.class)
	@lombok.ToString.Exclude
	@Schema(description = "租户自定义脱敏词，最多200项，每项1至256字符")
	private List<String> gatewayMaskingWords = List.of();

	@TableField(exist = false)
	@Schema(description = "最近调用时间")
	private LocalDateTime lastCallTime;

	@Schema(description = "租户ID")
	private Long tenantId;

	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建人")
	private String createBy;

	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "修改人")
	private String updateBy;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "修改时间")
	private LocalDateTime updateTime;

}
