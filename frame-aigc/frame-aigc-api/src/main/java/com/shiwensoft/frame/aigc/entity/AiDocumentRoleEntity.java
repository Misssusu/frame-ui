package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 文档可见主体关系。
 *
 * @author frame
 * @date 2026-08-10
 */
@Data
@TenantTable
@TableName("ai_document_role")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "文档可见主体关系")
public class AiDocumentRoleEntity extends Model<AiDocumentRoleEntity> {

	/** 主体类型：user、dept、post、role；默认值兼容历史关系。 */
	private String subjectType = "role";

	/** 选择时的显示名称，主体失效后仍保留关系。 */
	private String subjectName;

	/**
	 * 文档ID。
	 */
	@Schema(description = "文档ID")
	private Long documentId;

	/**
	 * 可见主体ID；沿用 role_id 列，结合 subjectType 区分主体。
	 */
	@Schema(description = "可见主体ID")
	private Long roleId;

	/**
	 * 租户ID。
	 */
	@Schema(description = "租户ID")
	private Long tenantId;

}
