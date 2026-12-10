package com.shiwensoft.frame.flow.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.flow.entity.FlowNotice;
import org.flowable.task.service.impl.persistence.entity.TaskEntity;

import java.util.List;

/**
 * 流程通知事件：待办、催办与超时提醒的持久化及统一站内信投递。写入显式带租户，扫描线程没有租户上下文时由 {@code @TenantTable} 跳过租户过滤。
 */
public interface IFlowNoticeService extends IService<FlowNotice> {

	/**
	 * 在引擎事务内记录任务事件；持久化失败必须回滚引擎操作。
	 * @param task 引擎当前任务
	 * @param event FlowableEngineEventType 名称：TASK_CREATED、TASK_ASSIGNED、TASK_COMPLETED 或
	 * ENTITY_DELETED
	 */
	void record(TaskEntity task, String event);

	/**
	 * 发起人催办；锁定实例实现跨任务、跨进程的每十分钟限频。
	 * @param tenant 当前租户
	 * @param user 当前用户
	 * @param instance 流程实例 ID
	 * @return 本次接收催办的任务数
	 * @throws IllegalStateException 非发起人、已结束、无待办或催办过频
	 */
	int urge(long tenant, long user, String instance);

	/**
	 * 查询最多 100 条已到期的超时提醒。
	 * @return 只包含任务 ID 和租户 ID 的提醒
	 */
	List<FlowNotice> listDueReminders();

	/**
	 * 为到期任务记录一次超时提醒；只使用任务当前接收人，暂停或暂无接收人时十秒后再检查。
	 * @param tenant 任务所属租户
	 * @param taskId 到期任务 ID
	 */
	void remind(long tenant, String taskId);

	/**
	 * 查询最多 100 条到期的待投递或待撤销通知事件。
	 * @return 只包含 ID 的通知事件
	 */
	List<FlowNotice> listDueNotices();

	/**
	 * 在独立事务中处理一条通知事件，行锁防止扫描器与提交后回调并发处理同一事件。
	 * <p>
	 * READY 且任务仍归原接收人时投递，否则撤销；REMOVING 删除原接收人的接收记录后置为 CANCELLED。
	 * @param id 通知事件 ID
	 * @throws IllegalStateException 站内信发送或删除失败，状态保持不变，由扫描器延迟重试
	 */
	void deliverNotice(String id);

	/**
	 * 投递或撤销失败后延迟一分钟再试。
	 * @param id 通知事件 ID
	 */
	void delayNotice(String id);

}
