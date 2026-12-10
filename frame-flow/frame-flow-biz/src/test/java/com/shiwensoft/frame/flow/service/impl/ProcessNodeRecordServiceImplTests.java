package com.shiwensoft.frame.flow.service.impl;

import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.flow.constant.NodeStatusEnum;
import com.shiwensoft.frame.flow.dto.ProcessNodeRecordParamDto;
import com.shiwensoft.frame.flow.entity.ProcessNodeRecord;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcessNodeRecordServiceImplTests {

	@Mock
	private LambdaQueryChainWrapper<ProcessNodeRecord> activeRecordQuery;

	private ProcessNodeRecordServiceImpl service;

	@BeforeEach
	void setUp() {
		service = spy(new ProcessNodeRecordServiceImpl());
		doReturn(activeRecordQuery).when(service).lambdaQuery();
		when(activeRecordQuery.eq(any(SFunction.class), any())).thenReturn(activeRecordQuery);
		when(activeRecordQuery.orderByAsc(any(SFunction.class))).thenReturn(activeRecordQuery);
		when(activeRecordQuery.last(anyString())).thenReturn(activeRecordQuery);
	}

	@Test
	void startReusesActiveRecordForSameProcessNodeRound() {
		ProcessNodeRecord existing = new ProcessNodeRecord()
				.setId(101L)
				.setProcessInstanceId("process-1")
				.setNodeId("approve-1")
				.setStatus(NodeStatusEnum.JXZ.getCode());
		when(activeRecordQuery.one()).thenReturn(existing);

		R result = service.start(request());

		assertThat(result.getCode()).isZero();
		assertThat(result.getData()).isEqualTo(101L);
		verify(service, never()).save(any(ProcessNodeRecord.class));
	}

	private ProcessNodeRecordParamDto request() {
		ProcessNodeRecordParamDto request = new ProcessNodeRecordParamDto();
		request.setFlowId("flow-1");
		request.setProcessInstanceId("process-1");
		request.setNodeId("approve-1");
		request.setNodeName("会签审批");
		request.setExecutionId("execution-2");
		return request;
	}

}
