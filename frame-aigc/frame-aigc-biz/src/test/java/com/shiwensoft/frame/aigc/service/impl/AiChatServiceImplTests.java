package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.json.JSONUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.config.FrameAICoreConfiguration;
import com.shiwensoft.frame.aigc.constant.ChatTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageContext;
import com.shiwensoft.frame.aigc.dto.ChatRiskConfigDTO;
import com.shiwensoft.frame.aigc.support.chatrisk.ChatRiskConfigService;
import com.shiwensoft.frame.aigc.service.AiBillService;
import com.shiwensoft.frame.aigc.support.rule.UserRiskControlRule;
import com.shiwensoft.frame.aigc.entity.AiBillEntity;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import com.yomahub.liteflow.flow.LiteflowResponse;
import com.shiwensoft.frame.aigc.dto.VisibilitySubject;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.mapper.AiChatRecordMapper;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.service.Mem0MemoryService;
import com.shiwensoft.frame.aigc.support.a2a.AgentExecutionFacade;
import com.shiwensoft.frame.aigc.support.provider.ChatMemoryAdvisorProvider;
import com.shiwensoft.frame.aigc.support.rule.ChatRule;
import com.shiwensoft.frame.aigc.support.util.ChatMessageContextHolder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.yomahub.liteflow.core.FlowExecutor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.SessionService;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.shiwensoft.frame.aigc.constant.AiChatConstants.CHANNEL_ILINK;
import static com.shiwensoft.frame.aigc.constant.AiChatConstants.CHAT_RULE_ILINK_BOT;
import static com.shiwensoft.frame.aigc.constant.AiChatConstants.END_MSG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link AiChatServiceImpl} 单元测试。
 *
 * @author frame
 * @date 2026/06/17
 */
@ExtendWith(MockitoExtension.class)
class AiChatServiceImplTests {

	@Mock
	private AiDatasetMapper datasetMapper;

	@Mock
	private AiChatRecordMapper recordMapper;

	@Mock
	private ChatMemoryAdvisorProvider chatMemoryProvider;

	private SessionService sessionService;

	@Mock
	private AgentExecutionFacade agentExecutionFacade;

	@Mock
	private Mem0MemoryService mem0MemoryService;

	@Mock
	private ChatRule ilinkBotChatRule;

	@Mock
	private ChatRule vectorChatRule;

	private AiChatServiceImpl service;

	@BeforeEach
	void setUp() {
		Map<String, ChatRule> chatRuleMap = Map.of(CHAT_RULE_ILINK_BOT, ilinkBotChatRule,
				ChatTypeEnums.VECTOR_CHAT.getType(), vectorChatRule);
		sessionService = new FrameAICoreConfiguration().sessionService();
		service = new AiChatServiceImpl(Optional.<FlowExecutor>empty(), chatRuleMap, datasetMapper, recordMapper,
				chatMemoryProvider, sessionService, agentExecutionFacade, mem0MemoryService);
	}

	@AfterEach
	void tearDown() {
		ChatMessageContextHolder.clear();
		TenantContextHolder.clear();
	}

	@Test
	void clearMemoryDeletesOnlyTheRequestedSession() {
		sessionService.create(CreateSessionRequest.builder().id("first").build());
		sessionService.create(CreateSessionRequest.builder().id("second").build());

		assertThat(service.clearMemory("first")).isTrue();
		assertThat(sessionService.findById("first")).isNull();
		assertThat(sessionService.findById("second")).isNotNull();
		verify(chatMemoryProvider).clearByConversationId("first");
		verify(agentExecutionFacade).removeConversation("first");
	}

	@Test
	void multiDatasetScopeSurvivesRecordAndSseRoundTrip() throws Exception {
		ChatMessageDTO message = new ObjectMapper()
			.readValue("{\"content\":\"报销\",\"datasetIds\":[\"101\",\"102\",\"101\"]}", ChatMessageDTO.class);
		assertThat(message.isDatasetSelectionValid()).isTrue();
		service.saveInternalConnectionParams(message, 1L, "tester", 1L);
		ArgumentCaptor<AiChatRecordEntity> recordCaptor = ArgumentCaptor.forClass(AiChatRecordEntity.class);
		verify(recordMapper).insert(recordCaptor.capture());
		AiChatRecordEntity saved = recordCaptor.getValue();
		assertThat(saved.getDatasetId()).isEqualTo(101L);
		when(recordMapper.selectById(99L)).thenReturn(saved);
		when(vectorChatRule.process(any())).thenReturn(Flux.just(new AiMessageResultDTO("answer")));
		service.chatList(99L).collectList().block();
		ArgumentCaptor<ChatMessageDTO> restored = ArgumentCaptor.forClass(ChatMessageDTO.class);
		verify(vectorChatRule).process(restored.capture());
		assertThat(restored.getValue().getDatasetIds()).containsExactly(101L, 102L);
	}

	@Test
	void chatListUsesIlinkBotRuleWhenChannelIsIlink() {
		when(recordMapper.selectById(99L)).thenReturn(record());
		when(ilinkBotChatRule.process(any())).thenReturn(Flux.just(new AiMessageResultDTO("answer")));

		List<AiMessageResultDTO> results = service.chatList(99L).collectList().block();

		assertThat(results).extracting(AiMessageResultDTO::getMessage).containsExactly("answer", END_MSG);

		ArgumentCaptor<ChatMessageDTO> messageCaptor = ArgumentCaptor.forClass(ChatMessageDTO.class);
		verify(ilinkBotChatRule).process(messageCaptor.capture());
		assertThat(messageCaptor.getValue().getExtDetails().getChannel()).isEqualTo(CHANNEL_ILINK);
		verify(mem0MemoryService).remember(messageCaptor.getValue(), "answer");
		verifyNoInteractions(vectorChatRule);
	}

	@Test
	void chatListRestoresTrustedRoleSnapshotFromRecord() {
		when(recordMapper.selectById(99L)).thenReturn(record(List.of(20L, 30L)));
		when(ilinkBotChatRule.process(any())).thenReturn(Flux.just(new AiMessageResultDTO("answer")));

		service.chatList(99L).collectList().block();

		ArgumentCaptor<ChatMessageDTO> messageCaptor = ArgumentCaptor.forClass(ChatMessageDTO.class);
		verify(ilinkBotChatRule).process(messageCaptor.capture());
		assertThat(messageCaptor.getValue().getExtDetails().getRoleIds()).containsExactly(20L, 30L);
	}

	@Test
	void roleSnapshotIsNotAcceptedOrExposedByJson() throws Exception {
		ObjectMapper objectMapper = new ObjectMapper();
		ChatMessageDTO message = new ChatMessageDTO();
		ChatMessageDTO.ExtDetails extDetails = new ChatMessageDTO.ExtDetails();
		extDetails.setRoleIds(List.of(20L));
		extDetails.setVisibilitySubject(new VisibilitySubject(1L, List.of(2L), List.of(3L), List.of(20L)));
		message.setExtDetails(extDetails);

		assertThat(objectMapper.writeValueAsString(message)).doesNotContain("roleIds", "visibilitySubject");
		ChatMessageDTO parsed = objectMapper.readValue(
				"{\"extDetails\":{\"roleIds\":[30],\"visibilitySubject\":{\"userId\":99}}}", ChatMessageDTO.class);
		assertThat(parsed.getExtDetails().getRoleIds()).isNull();
		assertThat(parsed.getExtDetails().getVisibilitySubject()).isNull();

		String storedDetails = JSONUtil.toJsonStr(extDetails);
		assertThat(JSONUtil.toBean(storedDetails, ChatMessageDTO.ExtDetails.class).getVisibilitySubject())
			.isEqualTo(extDetails.getVisibilitySubject());
		assertThat(JSONUtil.toBean(storedDetails, ChatMessageDTO.ExtDetails.class).getRoleIds()).containsExactly(20L);
	}

	@Test
	void internalSnapshotDrivesWhitelistAndUserScopedCount() {
		TenantContextHolder.setTenantId(1L);
		var record = record();
		record.setUsername("bound-user");
		var details = JSONUtil.toBean(record.getExtDetails(), ChatMessageDTO.ExtDetails.class);
		details.setVisibilitySubject(new VisibilitySubject(1L, List.of(2L), List.of(3L), List.of(4L)));
		record.setExtDetails(JSONUtil.toJsonStr(details));
		when(recordMapper.selectById(99L)).thenReturn(record);
		when(ilinkBotChatRule.process(any())).thenReturn(Flux.just(new AiMessageResultDTO("answer")));
		var executor = mock(FlowExecutor.class);
		var config = new ChatRiskConfigDTO();
		config.setTenantId(1L);
		config.setEnabled(true);
		config.setTimes(20);
		var risk = new ChatRiskConfigService(null, null, null, null);
		var bills = mock(AiBillService.class);
		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "risk-test"), AiBillEntity.class);
		when(executor.execute2Resp(anyString(), isNull(), any(ChatMessageContext.class))).thenAnswer(call -> {
			ChatMessageContext context = call.getArgument(2);
			assertThat(context.getUsername()).isEqualTo("bound-user");
			for (var item : Map.of("user", 1L, "dept", 2L, "post", 3L, "role", 4L).entrySet()) {
				var entry = new ChatRiskConfigDTO.WhitelistEntry();
				entry.setType(item.getKey());
				entry.setId(item.getValue());
				entry.setName("bound");
				config.setWhitelist(List.of(entry));
				assertThat(risk.isWhitelisted(config, context)).isTrue();
			}
			config.setWhitelist(List.of());
			config.setNoLimitUsernames(List.of("bound-user"));
			assertThat(risk.isWhitelisted(config, context)).isTrue();
			config.setNoLimitUsernames(List.of());
			assertThat(risk.isWhitelisted(config, context)).isFalse();
			context.setRiskConfig(config);
			var node = spy(new UserRiskControlRule(bills));
			doReturn(context).when(node).getContextBean(ChatMessageContext.class);
			node.process();
			var response = mock(LiteflowResponse.class);
			when(response.isSuccess()).thenReturn(true);
			when(response.getContextBean(ChatMessageContext.class)).thenReturn(context);
			return response;
		});
		var riskService = new AiChatServiceImpl(Optional.of(executor), Map.of(CHAT_RULE_ILINK_BOT, ilinkBotChatRule),
				datasetMapper, recordMapper, chatMemoryProvider, sessionService, agentExecutionFacade, mem0MemoryService);
		assertThat(riskService.chatList(99L).collectList().block()).extracting(AiMessageResultDTO::getMessage)
			.containsExactly("answer", END_MSG);
		ArgumentCaptor<LambdaQueryWrapper<AiBillEntity>> query = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
		verify(bills).count(query.capture());
		assertThat(query.getValue().getSqlSegment()).contains("create_by =");
		assertThat(query.getValue().getParamNameValuePairs()).containsValue("bound-user");
	}

	@Test
	void clientIdentityCannotGrantExemptionOrTriggerTenantWideCount() throws Exception {
		TenantContextHolder.setTenantId(1L);
		var forged = new ObjectMapper().readValue(
				"{\"extDetails\":{\"userId\":1,\"tenantId\":1,\"channel\":\"ilink\",\"visibilitySubject\":{\"userId\":1}}}", ChatMessageDTO.class);
		assertThat(forged.getExtDetails().getVisibilitySubject()).isNull();
		var record = record();
		record.setUsername("bound-user");
		record.setExtDetails(JSONUtil.toJsonStr(forged.getExtDetails()));
		when(recordMapper.selectById(99L)).thenReturn(record);
		var executor = mock(FlowExecutor.class);
		var bills = mock(AiBillService.class);
		when(executor.execute2Resp(anyString(), isNull(), any(ChatMessageContext.class))).thenAnswer(call -> {
			ChatMessageContext context = call.getArgument(2);
			assertThat(context.getRiskSubject()).isNull();
			assertThat(context.getUsername()).isNull();
			var config = new ChatRiskConfigDTO();
			config.setTenantId(1L);
			config.setEnabled(true);
			config.setTimes(20);
			config.setNoLimitUsernames(List.of("bound-user"));
			var risk = new ChatRiskConfigService(null, null, null, null);
			assertThat(risk.isWhitelisted(config, context)).isFalse();
			context.setRiskConfig(config);
			var node = spy(new UserRiskControlRule(bills));
			doReturn(context).when(node).getContextBean(ChatMessageContext.class);
			assertThatThrownBy(node::process).isInstanceOf(IllegalStateException.class).hasMessageContaining("可信用户名");
			var response = mock(LiteflowResponse.class);
			when(response.isSuccess()).thenReturn(false);
			return response;
		});
		var riskService = new AiChatServiceImpl(Optional.of(executor), Map.of(), datasetMapper, recordMapper,
				chatMemoryProvider, sessionService, agentExecutionFacade, mem0MemoryService);
		assertThat(riskService.chatList(99L).collectList().block()).extracting(AiMessageResultDTO::getMessage)
			.containsExactly("聊天风控暂不可用，请稍后重试", END_MSG);
		verifyNoInteractions(bills, ilinkBotChatRule, vectorChatRule);
	}

	private AiChatRecordEntity record() {
		return record(null);
	}

	private AiChatRecordEntity record(List<Long> roleIds) {
		ChatMessageDTO.ExtDetails extDetails = new ChatMessageDTO.ExtDetails();
		extDetails.setChannel(CHANNEL_ILINK);
		extDetails.setUserId(1L);
		extDetails.setTenantId(1L);
		extDetails.setRoleIds(roleIds);

		AiChatRecordEntity record = new AiChatRecordEntity();
		record.setRecordId(99L);
		record.setTenantId(1L);
		record.setDatasetId(10L);
		record.setQuestionText("你好");
		record.setConversationId("ilink:1:100:bot:u");
		record.setModelName("chat-model");
		record.setInnerFlag(YesNoEnum.YES.getCode());
		record.setWebsearchFlag(YesNoEnum.NO.getCode());
		record.setExtDetails(JSONUtil.toJsonStr(extDetails));
		return record;
	}

}
