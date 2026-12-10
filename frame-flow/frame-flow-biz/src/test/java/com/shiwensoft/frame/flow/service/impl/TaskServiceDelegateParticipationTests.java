package com.shiwensoft.frame.flow.service.impl;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.admin.api.entity.SysUser;
import com.shiwensoft.frame.admin.api.feign.RemoteUserService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.service.FrameUser;
import com.shiwensoft.frame.flow.constant.NodeStatusEnum;
import com.shiwensoft.frame.flow.constant.ProcessInstanceConstant;
import com.shiwensoft.frame.flow.dto.TaskParamDto;
import com.shiwensoft.frame.flow.entity.ProcessNodeRecord;
import com.shiwensoft.frame.flow.entity.ProcessNodeRecordAssignUser;
import com.shiwensoft.frame.flow.mapper.ProcessNodeRecordMapper;
import com.shiwensoft.frame.flow.mapper.ProcessTaskAddSignRecordMapper;
import com.shiwensoft.frame.flow.service.IFlowableEngineService;
import com.shiwensoft.frame.flow.service.IProcessCopyService;
import com.shiwensoft.frame.flow.service.IProcessInstanceRecordService;
import com.shiwensoft.frame.flow.service.IProcessNodeDataService;
import com.shiwensoft.frame.flow.service.IProcessNodeRecordAssignUserService;
import com.shiwensoft.frame.flow.service.IProcessNodeRecordService;
import com.shiwensoft.frame.flow.service.IProcessService;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceDelegateParticipationTests {

	private static final long USER_ID = 11L;
	private static final long TARGET_USER_ID = 31L;
	private static final long TENANT_ID = 1L;
	private static final long NODE_RECORD_ID = 101L;
	private static final String TASK_ID = "task-1";
	private static final String PROCESS_INSTANCE_ID = "process-1";
	private static final String NODE_ID = "approve-1";

	@Mock private IProcessService processService;
	@Mock private IProcessCopyService processCopyService;
	@Mock private IProcessNodeDataService nodeDataService;
	@Mock private IProcessNodeRecordAssignUserService processNodeRecordAssignUserService;
	@Mock private IProcessInstanceRecordService processInstanceRecordService;
	@Mock private IProcessNodeRecordService processNodeRecordService;
	@Mock private IFlowableEngineService flowableEngineService;
	@Mock private TaskService taskService;
	@Mock private HistoryService historyService;
	@Mock private RuntimeService runtimeService;
	@Mock private ObjectMapper objectMapper;
	@Mock private RemoteUserService remoteUserService;
	@Mock private ProcessNodeRecordMapper processNodeRecordMapper;
	@Mock private ProcessTaskAddSignRecordMapper processTaskAddSignRecordMapper;
	@Mock(answer = Answers.RETURNS_SELF) private TaskQuery taskQuery;
	@Mock private Task task;
	@Mock private BaseMapper<ProcessNodeRecordAssignUser> assignmentBaseMapper;

	@InjectMocks private TaskServiceImpl taskServiceImpl;

	@BeforeEach
	void setCurrentUserAndTenant() {
		FrameUser user = new FrameUser(USER_ID, "approver", List.of(), null, List.of(), List.of(), null, null,
				"审批人", "审批人", null, TENANT_ID, "password", true, true, "sys", true,
				LocalDateTime.now(), true, List.of());
		SecurityContextHolder.getContext()
				.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, "password", List.of()));
		TenantContextHolder.setTenantId(TENANT_ID);
	}

	@AfterEach
	void clearCurrentUserAndTenant() {
		SecurityContextHolder.clearContext();
		TenantContextHolder.clear();
	}

	@Test
	void delegateRejectsUserAlreadyParticipatingInCurrentRound() {
		when(taskService.createTaskQuery()).thenReturn(taskQuery);
		when(taskQuery.singleResult()).thenReturn(task);
		when(task.getId()).thenReturn(TASK_ID);
		when(task.getProcessInstanceId()).thenReturn(PROCESS_INSTANCE_ID);
		when(task.getTaskDefinitionKey()).thenReturn(NODE_ID);
		when(processNodeRecordAssignUserService.lambdaQuery())
				.thenAnswer(invocation -> new LambdaQueryChainWrapper<>(assignmentBaseMapper));
		when(assignmentBaseMapper.selectOne(any())).thenReturn(originalAssignment());
		when(assignmentBaseMapper.selectList(any())).thenReturn(List.of(originalAssignment(), targetAssignment()));
		when(processNodeRecordMapper.selectActiveByIdForUpdate(NODE_RECORD_ID, PROCESS_INSTANCE_ID, NODE_ID, TENANT_ID))
				.thenReturn(new ProcessNodeRecord().setId(NODE_RECORD_ID));
		TaskParamDto request = new TaskParamDto();
		request.setTaskId(TASK_ID);
		request.setTargetUserIdList(List.of(TARGET_USER_ID));
		R result = taskServiceImpl.delegateTask(request);

		assertThat(result.getCode()).isEqualTo(1);
		assertThat(result.getMsg()).isEqualTo("所选人员已参与本轮会签，请选择其他人");
		verify(flowableEngineService, never()).delegateTask(any(TaskParamDto.class));
	}

	private ProcessNodeRecordAssignUser originalAssignment() {
		return new ProcessNodeRecordAssignUser()
				.setNodeRecordId(NODE_RECORD_ID)
				.setTaskId(TASK_ID)
				.setUserId(USER_ID)
				.setInitialUserId(USER_ID)
				.setAssignmentOrigin(ProcessInstanceConstant.ASSIGNMENT_ORIGIN_ORIGINAL)
				.setStatus(NodeStatusEnum.JXZ.getCode());
	}

	private ProcessNodeRecordAssignUser targetAssignment() {
		return new ProcessNodeRecordAssignUser()
				.setNodeRecordId(NODE_RECORD_ID)
				.setTaskId("task-2")
				.setUserId(TARGET_USER_ID)
				.setStatus(NodeStatusEnum.JXZ.getCode());
	}

}
