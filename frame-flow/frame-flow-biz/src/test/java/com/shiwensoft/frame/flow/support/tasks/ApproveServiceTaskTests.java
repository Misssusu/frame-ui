package com.shiwensoft.frame.flow.support.tasks;

import cn.hutool.extra.spring.SpringUtil;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.flow.constant.ProcessInstanceConstant;
import com.shiwensoft.frame.flow.dto.Node;
import com.shiwensoft.frame.flow.dto.Refuse;
import com.shiwensoft.frame.flow.service.IProcessNodeDataService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.impl.persistence.entity.ExecutionEntityImpl;
import org.flowable.engine.runtime.ChangeActivityStateBuilder;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.ApplicationContext;
import org.springframework.context.support.GenericApplicationContext;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApproveServiceTaskTests {

	@Test
	void directRejectionMarksFinishReasonBeforeMovingToEnd() {
		ExecutionEntityImpl execution = mock(ExecutionEntityImpl.class);
		when(execution.getActivityId()).thenReturn("approve_service_task_approve-1");
		when(execution.getProcessDefinitionKey()).thenReturn("leave");
		when(execution.getProcessDefinitionId()).thenReturn("leave:1:deployment");
		when(execution.getProcessInstanceId()).thenReturn("process-7598");
		when(execution.getVariable("approve-1_approve_condition", Boolean.class)).thenReturn(false);

		RuntimeService runtimeService = mock(RuntimeService.class);
		ChangeActivityStateBuilder stateChangeBuilder = mock(ChangeActivityStateBuilder.class);
		when(runtimeService.createChangeActivityStateBuilder()).thenReturn(stateChangeBuilder);
		when(stateChangeBuilder.processInstanceId("process-7598")).thenReturn(stateChangeBuilder);
		when(stateChangeBuilder.moveActivityIdTo("approve_service_task_approve-1", "end"))
			.thenReturn(stateChangeBuilder);

		Refuse refuse = new Refuse();
		refuse.setHandler("TO_END");
		Node node = new Node();
		node.setRefuse(refuse);
		IProcessNodeDataService nodeDataService = mock(IProcessNodeDataService.class);
		when(nodeDataService.getPublishedNode("leave:1:deployment", "approve-1")).thenReturn(R.ok(node));

		ApplicationContext previousContext = SpringUtil.getApplicationContext();
		GenericApplicationContext context = new GenericApplicationContext();
		context.getBeanFactory().registerSingleton("runtimeService", runtimeService);
		context.getBeanFactory().registerSingleton("processNodeDataService", nodeDataService);
		context.refresh();
		new SpringUtil().setApplicationContext(context);
		try {
			new ApproveServiceTask().execute(execution);
		}
		finally {
			new SpringUtil().setApplicationContext(previousContext);
			context.close();
		}

		InOrder inOrder = inOrder(runtimeService, stateChangeBuilder);
		inOrder.verify(runtimeService)
			.setVariable("process-7598", ProcessInstanceConstant.FINISH_REASON_VAR,
					ProcessInstanceConstant.FINISH_REASON_REFUSE);
		inOrder.verify(stateChangeBuilder).moveActivityIdTo("approve_service_task_approve-1", "end");
		inOrder.verify(stateChangeBuilder).changeState();
		verify(runtimeService).createChangeActivityStateBuilder();
	}

}
