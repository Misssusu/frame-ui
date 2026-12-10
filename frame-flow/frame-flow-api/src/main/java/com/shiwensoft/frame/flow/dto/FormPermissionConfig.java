package com.shiwensoft.frame.flow.dto;

import lombok.Data;

/** 打开动态表单时查询字段权限的 REST 配置。 */
@Data
public class FormPermissionConfig {

	/** 是否启用 REST 权限查询；null 或 false 表示使用静态权限。 */
	private Boolean enabled;

	/** 已启用时必填的完整 HTTP(S) 地址，不能包含账号或片段。 */
	private String url;

}
