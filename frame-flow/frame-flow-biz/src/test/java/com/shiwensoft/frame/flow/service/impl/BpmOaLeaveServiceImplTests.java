package com.shiwensoft.frame.flow.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.shiwensoft.frame.flow.api.feign.RemoteFlowApiFlowService;
import com.shiwensoft.frame.flow.dto.ProcessInstanceParamDto;
import com.shiwensoft.frame.flow.entity.BpmOaLeaveEntity;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

class BpmOaLeaveServiceImplTests {

	@BeforeAll
	static void initializeTableInfo() {
		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "test"),
				BpmOaLeaveEntity.class);
	}

	@ParameterizedTest
	@CsvSource({ "0, 0", "1, 1", "3, 3", "9, 9" })
	void statusEventStoresFinishReasonAsLeaveStatus(String finishReason, int expectedStatus) {
		assertThat(captureLeaveStatus(finishReason)).isEqualTo(expectedStatus);
	}

	@Test
	void statusEventClearsLeaveStatusBeforeProcessFinishes() {
		assertThat(captureLeaveStatus(null)).isNull();
	}

	@SuppressWarnings({ "rawtypes", "unchecked" })
	private Integer captureLeaveStatus(String finishReason) {
		BpmOaLeaveServiceImpl service = spy(new BpmOaLeaveServiceImpl(mock(RemoteFlowApiFlowService.class)));
		doReturn(true).when(service).update(any(Wrapper.class));
		ProcessInstanceParamDto paramDto = new ProcessInstanceParamDto();
		paramDto.setProcessInstanceId("process-7598");
		paramDto.setFinishReason(finishReason);

		service.handleStatusEvent(paramDto);

		ArgumentCaptor<Wrapper<BpmOaLeaveEntity>> wrapperCaptor = ArgumentCaptor.forClass(Wrapper.class);
		verify(service).update(wrapperCaptor.capture());
		LambdaUpdateWrapper<BpmOaLeaveEntity> updateWrapper = (LambdaUpdateWrapper<BpmOaLeaveEntity>) wrapperCaptor
				.getValue();
		updateWrapper.getSqlSet();
		return (Integer) updateWrapper.getParamNameValuePairs().values().iterator().next();
	}

}
