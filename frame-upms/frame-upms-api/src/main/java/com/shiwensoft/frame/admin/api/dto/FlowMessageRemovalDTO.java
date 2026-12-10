package com.shiwensoft.frame.admin.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 精确撤销某次流程通知的接收记录，避免误删转办后新产生的通知。 */
@Data
public class FlowMessageRemovalDTO {

	/**
	 * 流程任务 ID，对应站内信 business_id
	 */
	@NotBlank
	private String taskId;

	/**
	 * 通知事件标识，格式为 flow: 加通知事件 ID，对应站内信 request_key
	 */
	@NotBlank
	private String requestKey;

	/**
	 * 原接收人用户 ID
	 */
	@NotNull
	private Long userId;

}
