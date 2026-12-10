package com.shiwensoft.frame.flow.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.Map;

/** 打开发起表单；initialData 为草稿与业务入口合并后的初始数据。 */
@Data
public class OpenProcessFormDto {

	/** 待发起流程的业务标识，必填。 */
	@NotBlank
	private String flowId;

	/** 可选初始数据，由调用方按草稿低于入口参数的优先级合并，覆盖表单默认值。 */
	private Map<String, Object> initialData;

	/** 恢复草稿时校验发布版本，防止将旧稿数据送给新版本的权限接口。 */
	private String draftVersion;

}
