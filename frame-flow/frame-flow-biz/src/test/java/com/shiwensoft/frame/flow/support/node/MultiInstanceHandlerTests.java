package com.shiwensoft.frame.flow.support.node;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.flow.constant.ProcessInstanceConstant;
import com.shiwensoft.frame.flow.dto.Node;
import com.shiwensoft.frame.flow.service.IProcessNodeDataService;
import org.flowable.engine.impl.persistence.entity.ExecutionEntityImpl;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MultiInstanceHandlerTests {

	@Test
	void countersignWaitsForDynamicallyExpandedInstanceCount() {
		IProcessNodeDataService nodeDataService = mock(IProcessNodeDataService.class);
		Node node = new Node();
		node.setMultipleMode(ProcessInstanceConstant.MULTIPLE_MODE_AL_SAME);
		when(nodeDataService.getPublishedNode("flow-1:1:deployment", "approve-1")).thenReturn(R.ok(node));
		MultiInstanceHandler handler = new MultiInstanceHandler(nodeDataService, Collections.emptyMap(),
				new ObjectMapper());
		ExecutionEntityImpl execution = mock(ExecutionEntityImpl.class);
		when(execution.getProcessDefinitionId()).thenReturn("flow-1:1:deployment");
		when(execution.getCurrentActivityId()).thenReturn("approve-1");
		when(execution.getVariable("approve-1_approve_condition")).thenReturn(true);
		when(execution.getVariable("nrOfInstances")).thenReturn(3);
		when(execution.getVariable("nrOfCompletedInstances")).thenReturn(2);

		assertThat(handler.completionCondition(execution)).isFalse();

		when(execution.getVariable("nrOfCompletedInstances")).thenReturn(3);
		assertThat(handler.completionCondition(execution)).isTrue();
	}

}
