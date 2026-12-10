package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.shiwensoft.frame.aigc.constant.AiExpertKindEnums;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 后台统一维护的专家及专家团。
 * <p>
 * 对应表 {@code ai_expert}。专家团成员只引用专家主键，不复制角色配置；Skill 仅挂在专家上。 {@code prompt}
 * 为管理员维护的职责说明，由桌面端同步后使用，不走提示词模板渲染。
 *
 * @author frame
 * @date 2026-09-11
 */
@Data
@TenantTable
@TableName(value = "ai_expert", autoResultMap = true)
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI专家管理")
public class AiExpertEntity extends Model<AiExpertEntity> {

	/**
	 * 主键，新增时由服务端生成
	 */
	@TableId(type = IdType.ASSIGN_UUID)
	@Schema(description = "专家ID，新增时忽略客户端传入值")
	private String expertId;

	/**
	 * 显示名称
	 */
	@NotBlank
	@Size(max = 60)
	@Schema(description = "名称，最长 60")
	private String name;

	/**
	 * 简介，列表与桌面端同步展示
	 */
	@NotBlank
	@Size(max = 600)
	@Schema(description = "简介，最长 600")
	private String description;

	/**
	 * 类型，取值见 {@link AiExpertKindEnums}
	 */
	@NotBlank
	@Pattern(regexp = AiExpertKindEnums.REGEXP)
	@Schema(description = "类型：agent 专家，team 专家团")
	private String kind;

	/**
	 * 专家职责或专家团协作要求
	 */
	@NotBlank
	@Size(max = 30000)
	@Schema(description = "提示词或协作要求，最长 30000")
	private String prompt;

	/**
	 * 头像，允许 URL 或 data URL
	 */
	@Size(max = 500000)
	@Schema(description = "头像地址，可空，最长 500000")
	private String avatar;

	/**
	 * 是否启用。停用后桌面端同步仍可见，但不能启动新任务
	 */
	@NotNull
	@Schema(description = "是否启用")
	private Boolean enabled;

	/** 分类内的展示顺序，仅排序接口维护。 */
	private Integer sortOrder;

	/**
	 * 专家关联的 Skill 主键列表；专家团必须为空
	 */
	@NotNull
	@Size(max = 50)
	@TableField(typeHandler = JacksonTypeHandler.class)
	@Schema(description = "关联 Skill ID 列表，专家团必须为空")
	private List<@NotBlank String> skillIds;

	/**
	 * 专家团主专家 ID；专家写入空串
	 */
	@Schema(description = "主专家ID，仅专家团使用")
	private String leadExpertId;

	/**
	 * 专家团参与成员 ID，不含主专家；专家写入空列表
	 */
	@NotNull
	@Size(max = 30)
	@TableField(typeHandler = JacksonTypeHandler.class)
	@Schema(description = "参与成员ID列表，不含主专家")
	private List<@NotBlank String> memberIds;

	/**
	 * 创建人，客户端传入值会被服务端丢弃
	 */
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建人")
	private String createBy;

	/**
	 * 创建时间，客户端传入值会被服务端丢弃
	 */
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

	/**
	 * 修改人，客户端传入值会被服务端丢弃
	 */
	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "修改人")
	private String updateBy;

	/**
	 * 修改时间，客户端传入值会被服务端丢弃
	 */
	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "修改时间")
	private LocalDateTime updateTime;

	/**
	 * 逻辑删除标记，客户端传入值会被服务端丢弃
	 */
	@TableLogic
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "删除标记")
	private String delFlag;

}
