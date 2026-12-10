package com.shiwensoft.frame.flow.support.listeners;

import com.shiwensoft.frame.flow.service.IFlowNoticeService;
import lombok.RequiredArgsConstructor;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType;
import org.flowable.common.engine.api.delegate.event.FlowableEntityEvent;
import org.flowable.common.engine.api.delegate.event.FlowableEvent;
import org.flowable.common.engine.api.delegate.event.FlowableEventListener;
import org.flowable.task.service.impl.persistence.entity.TaskEntity;
import org.springframework.beans.factory.ObjectProvider;
import java.util.Set;

/** 与引擎共用事务的持久化监听器，独立于允许失败的旧业务事件监听器。 */
@RequiredArgsConstructor
public class FlowDurableEventListener implements FlowableEventListener {

	private static final Set<String> EVENTS = Set.of(FlowableEngineEventType.TASK_CREATED.name(),
			FlowableEngineEventType.TASK_ASSIGNED.name(), FlowableEngineEventType.TASK_COMPLETED.name(),
			FlowableEngineEventType.ENTITY_DELETED.name());

	private final ObjectProvider<IFlowNoticeService> service;

	/**
	 * 记录目标任务事件。
	 * @param event 引擎事件
	 */
	@Override
	public void onEvent(FlowableEvent event) {
		if (EVENTS.contains(event.getType().toString()) && event instanceof FlowableEntityEvent entity
				&& entity.getEntity() instanceof TaskEntity task)
			service.getObject().record(task, event.getType().toString());
	}

	/**
	 * @return true，写入失败时回滚任务操作
	 */
	@Override
	public boolean isFailOnException() {
		return true;
	}

	/**
	 * @return false，在引擎事务中立即写入
	 */
	@Override
	public boolean isFireOnTransactionLifecycleEvent() {
		return false;
	}

	/**
	 * @return null，不使用提交后回调
	 */
	@Override
	public String getOnTransaction() {
		return null;
	}

}
