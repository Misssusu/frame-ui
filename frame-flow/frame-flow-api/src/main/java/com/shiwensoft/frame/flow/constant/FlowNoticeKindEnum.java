package com.shiwensoft.frame.flow.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 流程通知事件类型；编码与 flow_notice.kind 保持兼容，标签用于统一站内信标题。 */
@Getter
@RequiredArgsConstructor
public enum FlowNoticeKindEnum {

	/** 新分配的待办任务。 */
	TODO("TODO", "待办"),

	/** 发起人手动催办。 */
	URGE("URGE", "催办"),

	/** 审批节点超时提醒。 */
	OVERDUE("OVERDUE", "超时提醒");

	/** 持久化编码，不能随枚举重命名改变。 */
	private final String code;

	/** 站内信标题前缀。 */
	private final String label;

}
