package com.shiwensoft.frame.flow.service.impl;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.EnumUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.admin.api.dto.FlowMessageRemovalDTO;
import com.shiwensoft.frame.admin.api.dto.MessageNoticeDTO;
import com.shiwensoft.frame.admin.api.feign.RemoteMessageService;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import com.shiwensoft.frame.flow.constant.FlowNoticeKindEnum;
import com.shiwensoft.frame.flow.constant.FlowNoticeStatusEnum;
import com.shiwensoft.frame.flow.constant.NodeStatusEnum;
import com.shiwensoft.frame.flow.constant.NodeTypeEnum;
import com.shiwensoft.frame.flow.constant.ProcessInstanceConstant;
import com.shiwensoft.frame.flow.dto.Node;
import com.shiwensoft.frame.flow.entity.FlowNotice;
import com.shiwensoft.frame.flow.entity.ProcessInstanceRecord;
import com.shiwensoft.frame.flow.mapper.FlowNoticeMapper;
import com.shiwensoft.frame.flow.support.listeners.NodeTaskCompleteNotify;
import com.shiwensoft.frame.flow.support.listeners.FlowNoticeRemovalEvent;
import com.shiwensoft.frame.flow.service.IFlowNoticeService;
import com.shiwensoft.frame.flow.service.IProcessInstanceRecordService;
import com.shiwensoft.frame.flow.service.IProcessNodeDataService;
import lombok.RequiredArgsConstructor;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType;
import org.flowable.engine.TaskService;
import org.flowable.task.service.impl.persistence.entity.TaskEntity;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** 流程通知事件存储与投递；统一站内信由 upms 维护已读和删除状态。 */
@Service
@RequiredArgsConstructor
public class FlowNoticeServiceImpl extends ServiceImpl<FlowNoticeMapper, FlowNotice> implements IFlowNoticeService {

	private final NodeTaskCompleteNotify nodeTaskCompleteNotify;

	private final IProcessInstanceRecordService instanceRecordService;

	private final IProcessNodeDataService nodeService;

	private final TaskService taskService;

	private final RemoteMessageService messageService;

	private final ApplicationEventPublisher eventPublisher;

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void record(TaskEntity task, String event) {
		if (StrUtil.isBlank(task.getTenantId()) || StrUtil.isBlank(task.getProcessDefinitionId()))
			return;
		long tenant = Long.parseLong(task.getTenantId());
		boolean ended = FlowableEngineEventType.ENTITY_DELETED.name().equals(event)
				|| FlowableEngineEventType.TASK_COMPLETED.name().equals(event);
		if (ended) {
			cancelReminder(tenant, task.getId());
			removeTaskNotices(tenant, task.getId(), null);
		}
		else if (FlowableEngineEventType.TASK_ASSIGNED.name().equals(event)) {
			removeTaskNotices(tenant, task.getId(), task.getAssignee());
		}
		if (FlowableEngineEventType.ENTITY_DELETED.name().equals(event))
			return;
		Node node = TenantBroker.applyAs(tenant,
				t -> nodeService.getPublishedNode(task.getProcessDefinitionId(), task.getTaskDefinitionKey())
					.getData());
		if (Objects.isNull(node))
			return;
		if (FlowableEngineEventType.TASK_COMPLETED.name().equals(event)) {
			if (StrUtil.isNotBlank(node.getEventConfig()))
				nodeTaskCompleteNotify.notifyTaskCompleted(task, node.getEventConfig());
			return;
		}
		if (Objects.equals(node.getType(), NodeTypeEnum.ROOT.getValue())
				&& !Boolean.TRUE.equals(task.getVariable(ProcessInstanceConstant.REJECT_TO_STARTER_VAR)))
			return;
		if (Objects.nonNull(node.getReminderMinutes()) && node.getReminderMinutes() > 0) {
			LocalDateTime created = Objects.nonNull(task.getCreateTime())
					? DateUtil.toLocalDateTime(task.getCreateTime()) : LocalDateTime.now();
			FlowNotice reminder = notice(tenant, StrUtil.EMPTY,
					FlowNoticeKindEnum.OVERDUE.getCode() + StrUtil.COLON + task.getId(), FlowNoticeKindEnum.OVERDUE,
					task.getName(), task.getId(), task.getProcessInstanceId());
			reminder.setStatus(FlowNoticeStatusEnum.PENDING.getCode());
			reminder.setScheduledAt(created.plusMinutes(node.getReminderMinutes()));
			reminder.setReminderKey(task.getId());
			saveOnce(reminder);
		}
		if (StrUtil.isNotBlank(task.getAssignee())) {
			// 每次分配可追踪，TASK_CREATED 和首次 TASK_ASSIGNED 按同一接收人去重。
			saveOnce(notice(tenant, task.getAssignee(),
					"ASSIGNED:" + task.getId() + StrUtil.COLON + task.getAssignee() + StrUtil.COLON
							+ task.getRevision(),
					FlowNoticeKindEnum.TODO, task.getName(), task.getId(), task.getProcessInstanceId()));
		}
	}

	/** 构造立即投递的通知事件；超时提醒由调用方改为待到期状态。 */
	private FlowNotice notice(long tenant, String user, String event, FlowNoticeKindEnum kind, String title,
			String task, String instance) {
		LocalDateTime now = LocalDateTime.now();
		FlowNotice notice = new FlowNotice();
		notice.setTenantId(tenant);
		notice.setUserId(user);
		notice.setEventKey(event);
		notice.setKind(kind.getCode());
		notice.setTitle(StrUtil.maxLength(StrUtil.blankToDefault(title, "流程任务"), 200));
		notice.setTaskId(task);
		notice.setInstanceId(instance);
		notice.setCreatedAt(now);
		notice.setScheduledAt(now);
		notice.setStatus(FlowNoticeStatusEnum.READY.getCode());
		return notice;
	}

	/** 唯一键负责去重；MySQL 唯一键冲突只回滚当前语句，不影响外层引擎事务。 */
	private void saveOnce(FlowNotice notice) {
		try {
			save(notice);
		}
		catch (DuplicateKeyException ignored) {
			// 同一事件已记录。
		}
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public int urge(long tenant, long user, String instance) {
		ProcessInstanceRecord record = instanceRecordService.lambdaQuery()
			.eq(ProcessInstanceRecord::getProcessInstanceId, instance)
			.eq(ProcessInstanceRecord::getUserId, user)
			.last("LIMIT 1 FOR UPDATE")
			.one();
		if (Objects.isNull(record))
			throw new IllegalStateException("流程不存在或无权访问");
		if (!Objects.equals(record.getStatus(), NodeStatusEnum.JXZ.getCode()))
			throw new IllegalStateException("流程已结束，不能催办");
		String flowName = StrUtil.blankToDefault(record.getName(), "流程申请");
		var tasks = taskService.createTaskQuery()
			.processInstanceId(instance)
			.taskTenantId(String.valueOf(tenant))
			.active()
			.list();
		if (tasks.isEmpty())
			throw new IllegalStateException("当前没有待处理的审批，暂时无法催办");
		if (lambdaQuery().eq(FlowNotice::getTenantId, tenant)
			.eq(FlowNotice::getInstanceId, instance)
			.eq(FlowNotice::getKind, FlowNoticeKindEnum.URGE.getCode())
			.gt(FlowNotice::getCreatedAt, LocalDateTime.now().minusMinutes(10))
			.exists())
			throw new IllegalStateException("已发送催办，请 10 分钟后重试。");
		int count = 0;
		String event = UUID.randomUUID().toString();
		for (var task : tasks) {
			if (StrUtil.isBlank(task.getAssignee()))
				continue;
			// 建模时会在节点名称末尾追加五位随机数，通知展示时移除内部后缀。
			String nodeName = StrUtil.blankToDefault(task.getName(), "审批").replaceFirst("\\[\\d{5}\\]$", StrUtil.EMPTY);
			save(notice(tenant, task.getAssignee(),
					FlowNoticeKindEnum.URGE.getCode() + StrUtil.COLON + event + StrUtil.COLON + task.getId(),
					FlowNoticeKindEnum.URGE, flowName + " · " + nodeName, task.getId(), instance));
			count++;
		}
		if (count == 0)
			throw new IllegalStateException("当前待办尚未分配处理人，暂时无法催办");
		return count;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public List<FlowNotice> listDueReminders() {
		return lambdaQuery().select(FlowNotice::getTaskId, FlowNotice::getTenantId)
			.eq(FlowNotice::getStatus, FlowNoticeStatusEnum.PENDING.getCode())
			.le(FlowNotice::getScheduledAt, LocalDateTime.now())
			.orderByAsc(FlowNotice::getScheduledAt)
			.page(new Page<>(1, 100, false))
			.getRecords();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public void remind(long tenant, String taskId) {
		LocalDateTime now = LocalDateTime.now();
		FlowNotice watch = lambdaQuery().eq(FlowNotice::getReminderKey, taskId)
			.eq(FlowNotice::getTenantId, tenant)
			.eq(FlowNotice::getStatus, FlowNoticeStatusEnum.PENDING.getCode())
			.le(FlowNotice::getScheduledAt, now)
			.last("FOR UPDATE")
			.one();
		if (Objects.isNull(watch))
			return;
		var task = taskService.createTaskQuery().taskId(taskId).taskTenantId(String.valueOf(tenant)).singleResult();
		if (Objects.isNull(task)) {
			cancelReminder(tenant, taskId);
			return;
		}
		var update = lambdaUpdate().eq(FlowNotice::getId, watch.getId())
			.eq(FlowNotice::getStatus, FlowNoticeStatusEnum.PENDING.getCode());
		if (task.isSuspended() || StrUtil.isBlank(task.getAssignee())) {
			update.set(FlowNotice::getScheduledAt, now.plusSeconds(10)).update();
			return;
		}
		update.set(FlowNotice::getUserId, task.getAssignee())
			.set(FlowNotice::getTitle, StrUtil.maxLength(StrUtil.blankToDefault(task.getName(), "流程任务"), 200))
			.set(FlowNotice::getStatus, FlowNoticeStatusEnum.READY.getCode())
			.set(FlowNotice::getScheduledAt, now)
			.set(FlowNotice::getCreatedAt, now)
			.update();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public List<FlowNotice> listDueNotices() {
		return lambdaQuery().select(FlowNotice::getId)
			.in(FlowNotice::getStatus, FlowNoticeStatusEnum.READY.getCode(), FlowNoticeStatusEnum.REMOVING.getCode())
			.le(FlowNotice::getScheduledAt, LocalDateTime.now())
			.orderByAsc(FlowNotice::getScheduledAt)
			.page(new Page<>(1, 100, false))
			.getRecords();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	@Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
	public void deliverNotice(String id) {
		FlowNotice row = lambdaQuery().eq(FlowNotice::getId, id)
			.in(FlowNotice::getStatus, FlowNoticeStatusEnum.READY.getCode(), FlowNoticeStatusEnum.REMOVING.getCode())
			.last("FOR UPDATE")
			.one();
		if (Objects.isNull(row))
			return;
		if (FlowNoticeStatusEnum.REMOVING.getCode().equals(row.getStatus())) {
			removeNotice(row);
			return;
		}
		// 出队前核对任务与接收人，避免完成或转办后的旧通知再次投递。
		var task = taskService.createTaskQuery().taskId(row.getTaskId())
			.taskTenantId(String.valueOf(row.getTenantId())).singleResult();
		if (Objects.isNull(task) || !Objects.equals(task.getAssignee(), row.getUserId())) {
			removeNotice(row);
			return;
		}
		MessageNoticeDTO notice = new MessageNoticeDTO();
		// 站内信分类，upms 尚无对应常量。
		notice.setCategory("1");
		notice.setAllFlag(YesNoEnum.NO.getCode());
		notice.setUserIds(List.of(Long.parseLong(row.getUserId())));
		String label = EnumUtil.getBy(FlowNoticeKindEnum::getCode, row.getKind(), FlowNoticeKindEnum.TODO).getLabel();
		notice.setTitle(label + StrUtil.COLON + row.getTitle());
		notice.setContent("您有一条" + label + "消息，请打开对应审批任务处理。");
		notice.setBusinessType("FLOW_TASK");
		notice.setBusinessId(row.getTaskId());
		notice.setRequestKey("flow:" + id);
		var result = TenantBroker.applyAs(row.getTenantId(), t -> messageService.sendNotice(notice));
		if (Objects.isNull(result) || result.getCode() != 0)
			throw new IllegalStateException("流程站内信发送失败");
		lambdaUpdate().set(FlowNotice::getStatus, FlowNoticeStatusEnum.SENT.getCode())
			.set(FlowNotice::getSentAt, LocalDateTime.now())
			.eq(FlowNotice::getId, id)
			.update();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void delayNotice(String id) {
		lambdaUpdate().set(FlowNotice::getScheduledAt, LocalDateTime.now().plusSeconds(60))
			.eq(FlowNotice::getId, id)
			.in(FlowNotice::getStatus, FlowNoticeStatusEnum.READY.getCode(), FlowNoticeStatusEnum.REMOVING.getCode())
			.update();
	}

	/** 引擎事务内持久化撤销意图；提交后立即执行，远程失败由原投递扫描器重试。 */
	private void removeTaskNotices(long tenant, String taskId, String currentAssignee) {
		var rows = lambdaQuery().eq(FlowNotice::getTenantId, tenant)
			.eq(FlowNotice::getTaskId, taskId)
			.ne(StrUtil.isNotBlank(currentAssignee), FlowNotice::getUserId, currentAssignee)
			.in(FlowNotice::getStatus, FlowNoticeStatusEnum.READY.getCode(), FlowNoticeStatusEnum.SENT.getCode())
			.list();
		if (rows.isEmpty())
			return;
		List<String> ids = rows.stream().map(FlowNotice::getId).toList();
		lambdaUpdate().in(FlowNotice::getId, ids)
			.eq(FlowNotice::getTenantId, tenant)
			.in(FlowNotice::getStatus, FlowNoticeStatusEnum.READY.getCode(), FlowNoticeStatusEnum.SENT.getCode())
			.set(FlowNotice::getStatus, FlowNoticeStatusEnum.REMOVING.getCode())
			.set(FlowNotice::getScheduledAt, LocalDateTime.now()).update();
		eventPublisher.publishEvent(new FlowNoticeRemovalEvent(ids));
	}

	private void removeNotice(FlowNotice row) {
		FlowMessageRemovalDTO removal = new FlowMessageRemovalDTO();
		removal.setTaskId(row.getTaskId());
		removal.setRequestKey("flow:" + row.getId());
		removal.setUserId(Long.parseLong(row.getUserId()));
		var result = TenantBroker.applyAs(row.getTenantId(), t -> messageService.removeFlowNotice(removal));
		if (Objects.isNull(result) || result.getCode() != CommonConstants.SUCCESS
				|| !Boolean.TRUE.equals(result.getData()))
			throw new IllegalStateException("流程站内信删除失败");
		lambdaUpdate().eq(FlowNotice::getId, row.getId())
			.set(FlowNotice::getStatus, FlowNoticeStatusEnum.CANCELLED.getCode()).update();
	}

	private void cancelReminder(long tenant, String task) {
		lambdaUpdate().set(FlowNotice::getStatus, FlowNoticeStatusEnum.CANCELLED.getCode())
			.eq(FlowNotice::getTenantId, tenant)
			.eq(FlowNotice::getReminderKey, task)
			.eq(FlowNotice::getStatus, FlowNoticeStatusEnum.PENDING.getCode())
			.update();
	}

}
