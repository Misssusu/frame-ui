package com.shiwensoft.frame.flow.support.tasks;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import com.shiwensoft.frame.flow.constant.NodeStatusEnum;
import com.shiwensoft.frame.flow.constant.ProcessInstanceConstant;
import com.shiwensoft.frame.flow.dto.Node;
import com.shiwensoft.frame.flow.dto.Refuse;
import com.shiwensoft.frame.flow.entity.ProcessNodeRecord;
import com.shiwensoft.frame.flow.entity.ProcessNodeRecordAssignUser;
import com.shiwensoft.frame.flow.service.IProcessNodeDataService;
import com.shiwensoft.frame.flow.service.IProcessNodeRecordService;
import com.shiwensoft.frame.flow.service.IProcessNodeRecordAssignUserService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.delegate.DelegateExecution;
import org.flowable.engine.delegate.JavaDelegate;
import org.flowable.engine.impl.persistence.entity.ExecutionEntityImpl;
import org.flowable.engine.impl.util.CommandContextUtil;
import org.flowable.engine.runtime.Execution;

import java.util.Date;
import java.util.List;

/**
 * 审批服务任务
 * <p>
 * Flowable服务任务（Service Task）实现，用于处理审批节点的自动化逻辑。 该任务在审批节点执行后自动触发，根据审批结果（通过/拒绝）决定流程的走向。
 * <p>
 * 主要功能： 1. 读取审批节点的审批结果 2. 如果审批通过，流程继续正常执行 3. 如果审批拒绝，根据配置执行拒绝策略（跳转到指定节点或结束流程）
 * <p>
 * 使用方式： 在流程定义中，将此类配置为审批节点后的服务任务， 任务ID需要遵循命名规则：approve_service_task_{nodeId}
 *
 * @author frame
 */
public class ApproveServiceTask implements JavaDelegate {

	/**
	 * 执行审批服务任务
	 * <p>
	 * 根据审批节点的审批结果决定流程的下一步走向。 如果审批通过，流程正常继续；如果审批拒绝，执行拒绝策略。
	 * @param execution 流程执行上下文，包含流程实例信息和变量
	 */
	@Override
	public void execute(DelegateExecution execution) {
		// 转换为实现类以访问额外的方法
		ExecutionEntityImpl entity = (ExecutionEntityImpl) execution;

		// 从执行上下文中提取关键标识符
		String currentActivityId = entity.getActivityId(); // 当前活动ID
		String processDefinitionId = entity.getProcessDefinitionId(); // 实例绑定的发布版本
		String processInstanceId = entity.getProcessInstanceId(); // 流程实例ID

		// 从活动ID中提取节点标识符
		// 如果currentActivityId是"approve_service_task_node1"，则nodeId将是"node1"
		String nodeId = StrUtil.subAfter(currentActivityId, "approve_service_task_", true);

		// 获取此节点的审批条件变量
		// 变量名格式："{nodeId}_approve_condition"（例如："node1_approve_condition"）
		String conditionVarName = StrUtil.format("{}_approve_condition", nodeId);
		Boolean isApproved = execution.getVariable(conditionVarName, Boolean.class);

		// 只有当审批条件明确设置时才继续处理
		if (isApproved != null) {
			// 获取Flowable RuntimeService bean，用于工作流状态变更
			RuntimeService runtimeService = SpringUtil.getBean(RuntimeService.class);

			// 如果未批准，确定工作流重定向的位置
			if (!isApproved) {
				handleRejection(processDefinitionId, nodeId, currentActivityId, processInstanceId, runtimeService);
			}
			// 如果已批准，工作流将沿其正常路径继续（无需操作）
		}
	}

	/**
	 * 处理任务被拒绝时的流程重定向逻辑
	 * <p>
	 * 根据节点配置跳转到指定节点、发起人或结束节点。TO_START 会收回实例全部执行流，并结束被收回节点的本轮审批记录；
	 * 与引擎状态迁移共用当前审批事务，不覆盖已经完成的审批历史。
	 * @param processDefinitionId 流程定义 ID
	 * @param nodeId 当前节点标识符
	 * @param currentActivityId 当前活动标识符
	 * @param processInstanceId 流程实例标识符
	 * @param runtimeService 用于流程状态操作的运行时服务
	 */
	private void handleRejection(String processDefinitionId, String nodeId, String currentActivityId,
			String processInstanceId, RuntimeService runtimeService) {
		// 获取流程节点数据服务以获取节点配置数据
		IProcessNodeDataService processNodeDataService = SpringUtil.getBean(IProcessNodeDataService.class);

		// 查询节点的原始配置数据
		Node node = processNodeDataService.getPublishedNode(processDefinitionId, nodeId).getData();

		// 获取拒绝处理配置
		Refuse refuseConfig = node.getRefuse();

		if (refuseConfig != null) {
			String rejectionHandler = refuseConfig.getHandler();

			// 为当前流程实例创建状态变更构建器
			var stateChangeBuilder = runtimeService.createChangeActivityStateBuilder()
				.processInstanceId(processInstanceId);

			if (StrUtil.equals(rejectionHandler, "TO_NODE")) {
				// 根据拒绝设置重定向到特定节点
				stateChangeBuilder.moveActivityIdTo(currentActivityId, refuseConfig.getNodeId()).changeState();
			}
			else if (StrUtil.equals(rejectionHandler, ProcessInstanceConstant.USER_TASK_REFUSE_TYPE_TO_START)) {
				// 多实例结束后当前执行流尚未落库，必须使用包含命令缓存的执行树，并排除已删除的旧 scope。
				// 按活动迁移会合并为一个 root；按执行流迁移会为每条分支各建一个 root 待办。
				List<String> activityIds = CommandContextUtil.getExecutionEntityManager()
					.findChildExecutionsByProcessInstanceId(processInstanceId)
					.stream()
					.filter(child -> !child.isDeleted() && StrUtil.equals(child.getParentId(), processInstanceId))
					.map(Execution::getActivityId)
					.distinct()
					.toList();
				runtimeService.setVariable(processInstanceId, ProcessInstanceConstant.REJECT_TO_STARTER_VAR, true);

				// 先结束本轮活动记录，避免重提复用被收回的节点及参与人；迁移新建的 root 不应被关闭。
				Date now = new Date();
				SpringUtil.getBean(IProcessNodeRecordService.class)
					.lambdaUpdate()
					.set(ProcessNodeRecord::getStatus, NodeStatusEnum.YJS.getCode())
					.set(ProcessNodeRecord::getEndTime, now)
					.eq(ProcessNodeRecord::getProcessInstanceId, processInstanceId)
					.eq(ProcessNodeRecord::getStatus, NodeStatusEnum.JXZ.getCode())
					.update(new ProcessNodeRecord());
				SpringUtil.getBean(IProcessNodeRecordAssignUserService.class)
					.lambdaUpdate()
					.set(ProcessNodeRecordAssignUser::getStatus, ProcessInstanceConstant.ASSIGN_USER_STATUS_WITHDRAW)
					.set(ProcessNodeRecordAssignUser::getEndTime, Convert.toLocalDateTime(now))
					.set(ProcessNodeRecordAssignUser::getTaskType, "WITHDRAW")
					.eq(ProcessNodeRecordAssignUser::getProcessInstanceId, processInstanceId)
					.eq(ProcessNodeRecordAssignUser::getStatus, NodeStatusEnum.JXZ.getCode())
					.update(new ProcessNodeRecordAssignUser());
				stateChangeBuilder.moveActivityIdsToSingleActivityId(activityIds, "root").changeState();
			}
			else {
				// 默认行为：重定向到结束节点
				runtimeService.setVariable(processInstanceId, ProcessInstanceConstant.FINISH_REASON_VAR,
						ProcessInstanceConstant.FINISH_REASON_REFUSE);
				stateChangeBuilder.moveActivityIdTo(currentActivityId, "end").changeState();
			}
		}
		// 如果未设置refuseConfig，工作流将沿其正常路径继续
	}

}
