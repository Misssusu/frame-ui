package com.shiwensoft.frame.flow.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 个人流程草稿保存请求；租户和用户只能由认证上下文提供。标题和内容仅反序列化，避免操作日志记录个人表单。
 */
@Data
@Schema(description = "个人流程草稿保存请求")
public class FlowDraftDTO {

	/** 首次保存为空；更新时为已有草稿 ID。 */
	@Schema(description = "首次保存为空，更新使用已有草稿 ID")
	private String id;

	/** 草稿类型：DESIGN 流程设计，APPLICATION 动态表单申请。 */
	@NotBlank
	@Pattern(regexp = "DESIGN|APPLICATION", message = "草稿类型无效")
	@Schema(description = "草稿类型", allowableValues = { "DESIGN", "APPLICATION" })
	private String kind;

	/** 关联流程 ID；尚未建立流程的设计草稿为空串。 */
	@NotNull
	@Size(max = 64)
	@Schema(description = "关联流程 ID，尚未建立流程的设计草稿可为空串")
	private String flowId;

	/** 草稿标题，最多 200 字符。 */
	@NotBlank
	@Size(max = 200)
	@JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
	@Schema(description = "非空标题，最多 200 字符")
	private String title;

	/** 与 kind 对应的 JSON 对象字符串，最多 1 MB UTF-8；字节数和 JSON 结构由服务端校验。 */
	@NotBlank
	@JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
	@Schema(description = "与 kind 对应的 JSON 对象字符串，最多 1 MB UTF-8")
	private String payload;

	/** 首次保存为 0；更新时为读取到的版本号，冲突时拒绝覆盖。 */
	@Schema(description = "首次保存为 0，更新为读取时的版本号")
	private long revision;

}
