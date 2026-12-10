package com.shiwensoft.frame.aigc.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.util.List;

/** 当前租户的聊天风控配置；版本 0 表示尚未保存，使用固定初始配置。 */
@Data
public class ChatRiskConfigDTO {

	/** 用于检测表单所属租户；服务端仍以认证上下文确定查询和写入范围。 */
	@NotNull
	@Positive
	private Long tenantId;

	@NotNull
	@Min(0)
	private Integer version;

	@NotNull
	private Boolean enabled;

	@Min(1)
	@Max(100000)
	private Integer times;

	@Size(max = 200)
	private String errorMsg;

	@NotNull
	private Boolean sensitiveWord = false;

	@Size(max = 200)
	private String sensitiveMsg;

	/** 兼容原有用户名白名单，允许在界面中移除；新成员通过组织选择器添加。 */
	@NotNull
	@Size(max = 1000)
	private List<@NotBlank @Size(max = 64) String> noLimitUsernames;

	@NotNull
	@Size(max = 1000)
	private List<@NotNull @Valid WhitelistEntry> whitelist;

	/** 关闭风控时允许尚未填写规则，开启后才要求完整配置。 */
	@JsonIgnore
	@AssertTrue(message = "开启风控时请填写调用次数和超限提示，开启敏感词过滤时请填写敏感词提示")
	public boolean isEnabledConfigComplete() {
		return !Boolean.TRUE.equals(enabled) || (times != null && errorMsg != null && !errorMsg.isBlank()
				&& (!Boolean.TRUE.equals(sensitiveWord) || (sensitiveMsg != null && !sensitiveMsg.isBlank())));
	}

	/** name 仅用于显示，权限匹配只使用 type 和 id。部门不包含子部门。 */
	@Data
	public static class WhitelistEntry {
		@NotBlank
		@Pattern(regexp = "user|dept|post|role")
		private String type;

		@NotNull
		@Positive
		private Long id;

		@NotBlank
		@Size(max = 120)
		private String name;
	}

}
