package com.shiwensoft.frame.aigc.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.admin.api.feign.RemoteUserService;
import com.shiwensoft.frame.aigc.dto.AiFlowDTO;
import com.shiwensoft.frame.aigc.entity.AiFlowEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetUserMapper;
import com.shiwensoft.frame.aigc.mapper.AiFlowMapper;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.processor.AiFlowProcessor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AiFlowVisibilityTests {

	@Test
	void partialSavePreservesVisibilityButExplicitEmptyListClearsIt() throws Exception {
		AiDatasetUserMapper users = mock(AiDatasetUserMapper.class);
		AiFlowServiceImpl service = spy(new AiFlowServiceImpl(mock(AiFlowProcessor.class), mock(AiFlowMapper.class),
				users, mock(RemoteUserService.class)));
		doReturn(true).when(service).updateById(any(AiFlowEntity.class));
		ObjectMapper mapper = new ObjectMapper();

		service.updateFlow(mapper.readValue("{\"id\":1,\"dsl\":\"{}\"}", AiFlowDTO.class));
		verifyNoInteractions(users);

		service.updateFlow(mapper.readValue("{\"id\":1,\"visibleUsers\":[]}", AiFlowDTO.class));
		verify(users).delete(any(Wrapper.class));
		verifyNoMoreInteractions(users);
	}

	@Test
	void removesVisibilityOnlyAfterFlowDeletionSucceeds() {
		AiDatasetUserMapper users = mock(AiDatasetUserMapper.class);
		AiFlowServiceImpl service = spy(new AiFlowServiceImpl(mock(AiFlowProcessor.class), mock(AiFlowMapper.class),
				users, mock(RemoteUserService.class)));
		List<Long> ids = List.of(1L, 2L);
		doReturn(false, true).when(service).removeBatchByIds(ids);

		assertThat(service.removeFlows(ids)).isFalse();
		verifyNoInteractions(users);
		assertThat(service.removeFlows(ids)).isTrue();
		verify(users).delete(any(Wrapper.class));
	}

}
