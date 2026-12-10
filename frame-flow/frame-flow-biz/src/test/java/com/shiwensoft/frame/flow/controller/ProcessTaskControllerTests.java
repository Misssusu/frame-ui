package com.shiwensoft.frame.flow.controller;

import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.flow.dto.AddSignTaskDto;
import com.shiwensoft.frame.flow.service.ITaskService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProcessTaskControllerTests {

	@Test
	void originalApproverCanRequestBatchAddSignThroughPublicApi() throws Exception {
		ITaskService taskService = mock(ITaskService.class);
		when(taskService.addSign(org.mockito.ArgumentMatchers.any(AddSignTaskDto.class))).thenReturn(R.ok());
		MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ProcessTaskController(taskService)).build();

		mockMvc.perform(post("/task/addSign")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "taskId": "12501",
						  "targetUserIdList": [31, 32],
						  "reason": "需要法务和财务共同确认"
						}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value(0));

		ArgumentCaptor<AddSignTaskDto> captor = ArgumentCaptor.forClass(AddSignTaskDto.class);
		verify(taskService).addSign(captor.capture());
		assertThat(captor.getValue().getTaskId()).isEqualTo("12501");
		assertThat(captor.getValue().getTargetUserIdList()).containsExactly(31L, 32L);
		assertThat(captor.getValue().getReason()).isEqualTo("需要法务和财务共同确认");
	}

}
