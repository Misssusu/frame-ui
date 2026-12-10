package com.shiwensoft.frame.flow.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.shiwensoft.frame.common.core.util.TenantTable;
import lombok.Data;

import java.time.LocalDateTime;

/** 流程通知事件；READY 由扫描器投递到统一站内信，PENDING 为等待到期的超时提醒。 */
@Data
@TenantTable
@TableName("flow_notice")
public class FlowNotice {

	/** 通知事件 ID，同时作为站内信幂等键的一部分。 */
	@TableId(type = IdType.ASSIGN_UUID)
	private String id;

	/** 所属租户 ID。 */
	private Long tenantId;

	/** 接收人 ID；超时提醒到期前为空串，插入时保留该值。 */
	@TableField(insertStrategy = FieldStrategy.NOT_NULL)
	private String userId;

	/** 事件去重键，与租户、接收人组成唯一键。 */
	private String eventKey;

	/** 通知类型，见 FlowNoticeKindEnum。 */
	private String kind;

	/** 通知标题。 */
	private String title;

	/** 引擎任务 ID。 */
	private String taskId;

	/** 引擎流程实例 ID。 */
	private String instanceId;

	/** 创建时间；超时提醒到期时更新为提醒时间。 */
	private LocalDateTime createdAt;

	/** 状态，见 FlowNoticeStatusEnum。 */
	private String status;

	/** 计划投递或到期时间。 */
	private LocalDateTime scheduledAt;

	/** 投递到统一站内信的时间。 */
	private LocalDateTime sentAt;

	/** 超时提醒对应的任务 ID，每个任务最多一条。 */
	private String reminderKey;

}
