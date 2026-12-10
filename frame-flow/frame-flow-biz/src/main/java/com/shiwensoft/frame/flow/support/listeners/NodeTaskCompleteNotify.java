package com.shiwensoft.frame.flow.support.listeners;

import cn.hutool.core.convert.Convert;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.common.security.util.NonWebTokenContextHolder;
import com.shiwensoft.frame.flow.dto.ProcessInstanceParamDto;
import com.shiwensoft.frame.flow.dto.ProcessNodeRecordAssignUserParamDto;
import com.shiwensoft.frame.flow.entity.ProcessInstanceRecord;
import com.shiwensoft.frame.flow.event.FlowStatusEventPublisher;
import com.shiwensoft.frame.flow.mapper.ProcessInstanceRecordMapper;
import com.shiwensoft.frame.flow.support.utils.NodeUtil;
import lombok.extern.slf4j.Slf4j;
import org.flowable.task.service.impl.persistence.entity.TaskEntity;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.stereotype.Service;
import java.util.UUID;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;

/**
 * 流程实例状态通知及节点 HTTP 通知；HTTP 通知在事务提交后发送一次，失败不重试。
 *
 * @author frame
 */
@Service
@Slf4j
public class NodeTaskCompleteNotify {

	private final ProcessInstanceRecordMapper processInstanceRecordMapper;

	private final FlowStatusEventPublisher flowStatusEventPublisher;

	private final Executor notificationExecutor;

	public NodeTaskCompleteNotify(ProcessInstanceRecordMapper processInstanceRecordMapper,
			FlowStatusEventPublisher flowStatusEventPublisher,
			@Qualifier("flowNodeNotificationExecutor") Executor notificationExecutor) {
		this.processInstanceRecordMapper = processInstanceRecordMapper;
		this.flowStatusEventPublisher = flowStatusEventPublisher;
		this.notificationExecutor = notificationExecutor;
	}

	/** 节点完成后发送一次 HTTP 通知，先快照任务数据，事务回滚时不发送。 */
	public void notifyTaskCompleted(TaskEntity task, String target) {
		ProcessNodeRecordAssignUserParamDto payload = new ProcessNodeRecordAssignUserParamDto();
		payload.setFlowId(NodeUtil.getFlowId(task.getProcessDefinitionId()));
		payload.setProcessDefinitionId(task.getProcessDefinitionId());
		payload.setProcessInstanceId(task.getProcessInstanceId());
		payload.setNodeId(task.getTaskDefinitionKey());
		payload.setTaskId(task.getId());
		payload.setExecutionId(task.getExecutionId());
		payload.setUserId(Convert.toLong(task.getAssignee()));
		payload.setNodeName(task.getName());
		payload.setTaskType("COMPLETE");
		payload.setApproveDesc(Convert.toStr(task.getVariableLocal("approveDesc")));
		payload.setData(JSONUtil.toJsonStr(task.getVariables()));
		payload.setLocalData(JSONUtil.toJsonStr(task.getVariablesLocal()));
		String body = JSONUtil.toJsonStr(payload);
		String eventId = UUID.randomUUID().toString();
		String taskId = task.getId();
		String instanceId = task.getProcessInstanceId();
		Runnable submit = () -> {
			try {
				notificationExecutor.execute(() -> sendTaskCompleted(target, body, eventId, taskId, instanceId));
			}
			catch (Exception exception) {
				log.warn("节点完成通知未提交，事件 {}，任务 {}，实例 {}，原因 {}", eventId, taskId, instanceId,
					exception.getClass().getSimpleName());
			}
		};
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					submit.run();
				}
			});
		}
		else {
			submit.run();
		}
	}

	private void sendTaskCompleted(String target, String body, String eventId, String taskId, String instanceId) {
		try (HttpResponse response = HttpRequest.post(target)
			.header("X-Flow-Event-Id", eventId)
			.header("Idempotency-Key", eventId)
			.body(body)
			.timeout(10000)
			.setFollowRedirects(false)
			.execute()) {
			if (!response.isOk())
				log.warn("节点完成通知失败，事件 {}，任务 {}，实例 {}，HTTP {}", eventId, taskId, instanceId, response.getStatus());
		}
		catch (Exception exception) {
			log.warn("节点完成通知失败，事件 {}，任务 {}，实例 {}，原因 {}", eventId, taskId, instanceId,
				exception.getClass().getSimpleName());
		}
	}

	/**
	 * 异步发送流程实例状态变更通知
	 * <p>
	 * 当流程实例状态发生变更时，查询最新的流程实例记录状态， 并通过Redis发布流程状态变更事件，供订阅方消费处理。
	 * </p>
	 * @param token 安全令牌，用于在异步线程中传递认证信息
	 * @param instanceRecordParamDto 流程实例参数，包含流程实例ID等信息
	 */
	public void sendFlowNotify(String token, ProcessInstanceParamDto instanceRecordParamDto) {
		// 在异步线程中设置认证令牌
		NonWebTokenContextHolder.setToken(token);

		// 查询最新状态
		ProcessInstanceRecord processInstanceRecord = processInstanceRecordMapper
			.selectOne(Wrappers.<ProcessInstanceRecord>lambdaQuery()
				.eq(ProcessInstanceRecord::getProcessInstanceId, instanceRecordParamDto.getProcessInstanceId()));

		instanceRecordParamDto.setStatus(processInstanceRecord.getStatus());
		instanceRecordParamDto.setFinishReason(processInstanceRecord.getFinishReason());

		// 发布到 Redis
		flowStatusEventPublisher.publish(instanceRecordParamDto);
	}

}
