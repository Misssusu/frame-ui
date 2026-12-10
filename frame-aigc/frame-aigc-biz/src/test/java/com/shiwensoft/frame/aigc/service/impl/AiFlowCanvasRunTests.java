package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.admin.api.feign.RemoteUserService;
import com.shiwensoft.frame.aigc.dto.AiFlowExecuteDTO;
import com.shiwensoft.frame.aigc.entity.AiFlowEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetUserMapper;
import com.shiwensoft.frame.aigc.mapper.AiFlowMapper;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowOutputSink;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowDSLDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowExecuteResult;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.processor.AiFlowProcessor;
import com.shiwensoft.frame.common.security.service.FrameUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 画布试运行：只允许有编辑权限的内部用户使用请求中的 DSL，且不写库。
 */
class AiFlowCanvasRunTests {

	private static final String SAVED_DSL = "{\"nodes\":[{\"id\":\"saved_start\",\"type\":\"start\"}],\"connections\":[]}";

	private static final String CANVAS_DSL = "{\"nodes\":[{\"id\":\"canvas_start\",\"type\":\"start\"}],\"connections\":[]}";

	private AiFlowMapper flows;

	private AiFlowProcessor processor;

	private AiFlowServiceImpl service;

	@BeforeEach
	void setUp() {
		flows = mock(AiFlowMapper.class);
		processor = mock(AiFlowProcessor.class);
		AiDatasetUserMapper users = mock(AiDatasetUserMapper.class);
		AiFlowEntity flow = new AiFlowEntity();
		flow.setId(1L);
		flow.setDsl(SAVED_DSL);
		when(flows.selectById(1L)).thenReturn(flow);
		when(users.selectList(any())).thenReturn(List.of());
		when(processor.execute(any(), any(), any(), any(FlowOutputSink.class))).thenReturn(new AiFlowExecuteResult());
		service = new AiFlowServiceImpl(processor, flows, users, mock(RemoteUserService.class));
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void editorRunsCanvasDslWithoutPersisting() {
		login("knowledge_aiFlow_edit");

		service.executeFlowInternal(request(CANVAS_DSL, null));

		assertThat(executedNodeIds()).containsExactly("canvas_start");
		verify(flows, never()).updateById(any(AiFlowEntity.class));
		verify(flows, never()).insert(any(AiFlowEntity.class));
	}

	@Test
	void rejectsCanvasDslWithoutEditPermission() {
		login("knowledge_aiFlow_view");

		assertThatThrownBy(() -> service.executeFlowInternal(request(CANVAS_DSL, null))).isInstanceOf(FlowException.class)
			.hasMessageContaining("编辑权限");
		verifyNoInteractions(processor);
	}

	@Test
	void rejectsCanvasDslFromExternalCallerButKeepsSavedRun() {
		assertThatThrownBy(() -> service.executeFlowInternal(request(CANVAS_DSL, "secret")))
			.isInstanceOf(FlowException.class)
			.hasMessageContaining("内部用户");
		verifyNoInteractions(processor);

		service.executeFlowInternal(request(null, null));

		assertThat(executedNodeIds()).containsExactly("saved_start");
	}

	private List<String> executedNodeIds() {
		ArgumentCaptor<AiFlowDSLDefinition> dsl = ArgumentCaptor.forClass(AiFlowDSLDefinition.class);
		verify(processor).execute(any(), dsl.capture(), any(), any(FlowOutputSink.class));
		return dsl.getValue().getNodes().stream().map(AiNodeDefinition::getId).toList();
	}

	private static AiFlowExecuteDTO request(String dsl, String accessKey) {
		AiFlowExecuteDTO request = new AiFlowExecuteDTO();
		request.setId(1L);
		request.setDsl(dsl);
		request.setAccessKey(accessKey);
		return request;
	}

	private static void login(String... authorities) {
		FrameUser user = new FrameUser(2L, "editor", List.of(), 20L, List.of(20L), List.of(), null, null, null, "编辑者",
				null, 1L, "N/A", true, true, null, true, null, true, List.of());
		var granted = Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList();
		SecurityContextHolder.getContext()
			.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, "N/A", granted));
	}

}
