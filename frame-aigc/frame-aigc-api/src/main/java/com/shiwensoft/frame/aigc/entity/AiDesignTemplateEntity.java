package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.common.core.util.TenantTable;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;

/** 后台统一维护的创意设计资源。风格与设计指南随模板一起维护。 */
@Data
@TenantTable
@TableName("ai_design_template")
@EqualsAndHashCode(callSuper = true)
public class AiDesignTemplateEntity extends Model<AiDesignTemplateEntity> {

	/** 模板主键；新增时忽略客户端值，由服务端生成。 */
	@TableId(type = IdType.ASSIGN_UUID)
	private String id;

	/** 模板类型 ppt 或 poster，创建后不可更改。 */
	@NotBlank
	@Pattern(regexp = "ppt|poster")
	private String kind;

	/** 展示名称，保存时去除首尾空白。 */
	@NotBlank
	@Size(max = 100)
	private String name;

	/** 风格说明，保存时去除首尾空白。 */
	@NotBlank
	@Size(max = 1000)
	private String style;

	/** 合法 HTTP(S) 封面 URL，须含主机，显式端口范围为 0 至 65535。 */
	@NotBlank
	@Size(max = 2000)
	@Pattern(regexp = "https?://[^\\s]+")
	private String cover;

	/** 管理员维护的设计指南，供桌面端作为创作参考，不是系统内置提示词。 */
	@NotBlank
	@Size(max = 100000)
	private String guide;

	/** 桌面端分组名称，保存时去除首尾空白。 */
	@NotBlank
	@Size(max = 100)
	private String category;

	/** 分类内的展示顺序，仅排序接口维护。 */
	private Integer sortOrder;

	/** 是否启用；桌面端目录仅返回启用模板。 */
	@NotNull
	private Boolean enabled;

	/** 创建人，由框架写入，忽略客户端值。 */
	@TableField(fill = FieldFill.INSERT)
	private String createBy;

	/** 创建时间，由框架写入，忽略客户端值。 */
	@TableField(fill = FieldFill.INSERT)
	private LocalDateTime createTime;

	/** 最后修改人，由框架写入，忽略客户端值。 */
	@TableField(fill = FieldFill.INSERT_UPDATE)
	private String updateBy;

	/** 最后修改时间，由框架写入，忽略客户端值。 */
	@TableField(fill = FieldFill.INSERT_UPDATE)
	private LocalDateTime updateTime;

	/** 逻辑删除标记，由框架维护，忽略客户端值。 */
	@TableLogic
	@TableField(fill = FieldFill.INSERT)
	private String delFlag;

}
