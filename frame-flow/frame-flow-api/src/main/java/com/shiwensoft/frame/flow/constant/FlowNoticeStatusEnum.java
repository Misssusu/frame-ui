package com.shiwensoft.frame.flow.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 流程通知事件状态；READY 经统一信息推送发送后转为 SENT，待触发提醒随任务结束取消。
 */
@Getter
@RequiredArgsConstructor
public enum FlowNoticeStatusEnum {

	/** 等待截止时间，到期后确定当前审批人。 */
	PENDING("PENDING"),

	/** 等待投递到统一站内信。 */
	READY("READY"),

	/** 已投递到统一站内信，已读状态由 sys_message_relation 维护。 */
	SENT("SENT"),

	/** 任务结束或接收人变更，等待删除统一站内信的接收记录。 */
	REMOVING("REMOVING"),

	/** 任务已经结束，提醒已取消或接收记录已删除。 */
	CANCELLED("CANCELLED"),

	/** 旧监听没有截止时间，迁移后保留但不参与扫描。 */
	DISABLED("DISABLED");

	/** 数据库状态值，保持与已发布的三表结构兼容。 */
	private final String code;

}
