package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 资源可见主体权限。
 *
 * @author frame
 * @date 2026-04-24
 */
@Data
@TenantTable
@TableName("ai_dataset_user")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "知识库用户权限")
public class AiDatasetUserEntity extends Model<AiDatasetUserEntity> {

	/** 主体类型：user、dept、post、role；默认值兼容历史关系。 */
	private String subjectType = "user";

	/** 选择时的显示名称，主体失效后仍保留关系。 */
	private String subjectName;

	/**
	 * 资源类型：DATASET-知识库，FLOW-流程。
	 */
	@Schema(description = "资源类型")
	private String resourceType;

	/**
	 * 资源ID，resourceType 为 DATASET 时表示知识库ID，为 FLOW 时表示流程ID。
	 */
	@Schema(description = "知识库ID")
	private Long datasetId;

	/**
	 * 可见主体ID；沿用 user_id 列，结合 subjectType 区分主体。
	 */
	@Schema(description = "可见主体ID")
	private Long userId;

}
