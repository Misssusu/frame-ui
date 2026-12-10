package com.shiwensoft.frame.flow.service.impl;

import com.baomidou.mybatisplus.extension.conditions.update.LambdaUpdateChainWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.admin.api.feign.RemoteUserService;
import com.shiwensoft.frame.flow.constant.ProcessInstanceConstant;
import com.shiwensoft.frame.flow.dto.ProcessInstanceParamDto;
import com.shiwensoft.frame.flow.entity.ProcessInstanceRecord;
import com.shiwensoft.frame.flow.service.IProcessCopyService;
import com.shiwensoft.frame.flow.service.IProcessInstanceRecordService;
import com.shiwensoft.frame.flow.service.IProcessNodeRecordAssignUserService;
import com.shiwensoft.frame.flow.service.IProcessNodeRecordService;
import com.shiwensoft.frame.flow.service.IProcessService;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProcessInstanceServiceImplTests {

	@ParameterizedTest
	@ValueSource(strings = { ProcessInstanceConstant.FINISH_REASON_REFUSE,
			ProcessInstanceConstant.FINISH_REASON_WITHDRAW, ProcessInstanceConstant.FINISH_REASON_TERMINATE })
	void endPersistsExplicitFinishReasonWhenHistoricalApprovalVariableAppearsLast(String finishReason) {
		Map<String, Object> variables = new LinkedHashMap<>();
		variables.put("current_approve_condition", false);
		variables.put("previous_approve_condition", true);
		variables.put(ProcessInstanceConstant.FINISH_REASON_VAR, finishReason);

		assertThat(captureFinishReason(variables)).isEqualTo(finishReason);
	}

	@Test
	void endDefaultsToPassWhenNoExplicitFinishReasonExists() {
		Map<String, Object> variables = new LinkedHashMap<>();
		variables.put("approve_approve_condition", true);

		assertThat(captureFinishReason(variables)).isEqualTo(ProcessInstanceConstant.FINISH_REASON_PASS);
	}

	@SuppressWarnings({ "rawtypes", "unchecked" })
	private Object captureFinishReason(Map<String, Object> variables) {
		IProcessInstanceRecordService recordService = mock(IProcessInstanceRecordService.class);
		LambdaUpdateChainWrapper<ProcessInstanceRecord> update = mock(LambdaUpdateChainWrapper.class, RETURNS_SELF);
		when(recordService.lambdaUpdate()).thenReturn(update);
		doReturn(update).when(update).set(any(), any());
		doReturn(update).when(update).eq(any(), any());

		ProcessInstanceServiceImpl service = new ProcessInstanceServiceImpl(mock(RemoteUserService.class),
				mock(TaskService.class), mock(RuntimeService.class), mock(HistoryService.class), recordService,
				mock(IProcessCopyService.class), mock(IProcessService.class), mock(IProcessNodeRecordService.class),
				mock(IProcessNodeRecordAssignUserService.class), new ObjectMapper(),
				mock(com.shiwensoft.frame.flow.service.IProcessNodeDataService.class));
		ProcessInstanceParamDto request = new ProcessInstanceParamDto();
		request.setProcessInstanceId("process-7598");
		request.setParamMap(variables);

		service.end(request);

		ArgumentCaptor<Object> values = ArgumentCaptor.forClass(Object.class);
		verify(update, times(3)).set(any(), values.capture());
		return values.getAllValues().get(2);
	}

}
