package com.shiwensoft.frame.flow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/** 个人流程草稿；只允许所属租户和用户读写，保存不部署或启动流程。 */
@Data
@TenantTable
@TableName("flow_draft")
@Schema(description = "个人流程草稿")
public class FlowDraft {

	/** 草稿 ID。 */
	@TableId(type = IdType.ASSIGN_UUID)
	@Schema(description = "草稿ID")
	private String id;

	/** 所属租户 ID。 */
	@Schema(description = "所属租户ID")
	private Long tenantId;

	/** 草稿所属用户 ID。 */
	@Schema(description = "草稿所属用户ID")
	private Long userId;

	/** 草稿类型：DESIGN 流程设计，APPLICATION 申请。 */
	@Schema(description = "草稿类型", allowableValues = { "DESIGN", "APPLICATION" })
	private String kind;

	/** 关联流程 ID，未建立流程的设计草稿为空串。 */
	@Schema(description = "关联流程ID")
	private String flowId;

	/** 草稿标题，最多 200 字符。 */
	@Schema(description = "草稿标题")
	private String title;

	/** 草稿内容 JSON，列表查询不返回。 */
	@Schema(description = "草稿内容 JSON")
	private String payload;

	/** 乐观锁版本号，首次保存为 1，由 MyBatis-Plus 乐观锁插件校验并递增。 */
	@Version
	@Schema(description = "版本号")
	private Long revision;

	/** 最后保存时间。 */
	@Schema(description = "最后保存时间")
	private LocalDateTime updatedAt;

}
