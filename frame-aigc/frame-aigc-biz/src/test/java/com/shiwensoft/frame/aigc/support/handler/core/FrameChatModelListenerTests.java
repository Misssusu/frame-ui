package com.shiwensoft.frame.aigc.support.handler.core;

import com.shiwensoft.frame.aigc.dto.AiFlowExecuteDTO;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.service.AiBillService;
import com.shiwensoft.frame.aigc.service.AiChatRecordService;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.tokenizer.TokenCountEstimator;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static com.shiwensoft.frame.common.core.constant.CommonConstants.TENANT_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class FrameChatModelListenerTests {

	@Test
	void flowCallWithoutChatRecordBillsTheOriginatingTenantOnCompletion() {
		AiBillService bills = mock(AiBillService.class);
		AiChatRecordService records = mock(AiChatRecordService.class);
		var listener = new FrameChatModelListener(records, mock(TokenCountEstimator.class), bills);
		var request = ChatRequest.builder().modelName("flow-model").messages(UserMessage.from("问题")).build();
		var usage = new TokenUsage(3, 2);
		var response = ChatResponse.builder().aiMessage(AiMessage.from("回答")).tokenUsage(usage).build();
		Map<Object, Object> attributes = new ConcurrentHashMap<>();

		TenantContextHolder.setTenantId(37L);
		try {
			var flow = new AiFlowExecuteDTO();
			flow.setClientIp("192.0.2.1");
			FrameChatModelListener.withFlowBilling(flow, () -> {
				listener.onRequest(new ChatModelRequestContext(request, null, attributes));
				return null;
			});
		}
		finally {
			TenantContextHolder.clear();
		}
		listener.onResponse(new ChatModelResponseContext(response, request, null, attributes));

		verify(bills).saveBill(attributes, usage);
		assertThat(attributes).containsEntry(TENANT_ID, 37L).containsEntry("model", "flow-model")
			.containsEntry(AiChatRecordEntity.Fields.ip, "192.0.2.1");
		verifyNoInteractions(records);
	}

	@Test
	void responseWithoutUsageEstimatesAllTextInputsAndSavesBillAndRecord() {
		AiChatRecordService recordService = mock(AiChatRecordService.class);
		TokenCountEstimator estimator = mock(TokenCountEstimator.class);
		AiBillService billService = mock(AiBillService.class);
		FrameChatModelListener listener = new FrameChatModelListener(recordService, estimator, billService);
		ImageContent image = ImageContent.from("https://example.com/scene.png");
		ToolExecutionRequest toolRequest = ToolExecutionRequest.builder()
			.id("tool-1")
			.name("lookup")
			.arguments("{}")
			.build();
		ChatRequest request = ChatRequest.builder()
			.messages(SystemMessage.from("系统提示"),
					UserMessage.from(TextContent.from("问题"), image, TextContent.from("补充问题")),
					AiMessage.from("历史回答"), AiMessage.from(toolRequest),
					ToolExecutionResultMessage.builder()
						.id("tool-1")
						.toolName("lookup")
						.contents(TextContent.from("工具结果"), image)
						.build())
			.build();
		ChatResponse response = ChatResponse.builder().aiMessage(AiMessage.from("本次回答")).build();
		Map<Object, Object> attributes = new HashMap<>();
		attributes.put(AiChatRecordEntity.Fields.recordId, 100L);
		when(estimator.estimate("系统提示")).thenReturn(3);
		when(estimator.estimate("问题")).thenReturn(2);
		when(estimator.estimate("补充问题")).thenReturn(6);
		when(estimator.estimate("历史回答")).thenReturn(4);
		when(estimator.estimate("工具结果")).thenReturn(7);
		when(estimator.estimate("本次回答")).thenReturn(5);

		listener.onResponse(new ChatModelResponseContext(response, request, null, attributes));

		ArgumentCaptor<TokenUsage> usage = ArgumentCaptor.forClass(TokenUsage.class);
		verify(billService).saveBill(same(attributes), usage.capture());
		assertThat(usage.getValue().inputTokenCount()).isEqualTo(22);
		assertThat(usage.getValue().outputTokenCount()).isEqualTo(5);
		assertThat(usage.getValue().totalTokenCount()).isEqualTo(27);
		verify(recordService).saveRecord(attributes, "本次回答", true);
		verify(estimator).estimate("系统提示");
		verify(estimator).estimate("问题");
		verify(estimator).estimate("补充问题");
		verify(estimator).estimate("历史回答");
		verify(estimator).estimate("工具结果");
		verify(estimator).estimate("本次回答");
		verifyNoMoreInteractions(estimator);
	}

}
