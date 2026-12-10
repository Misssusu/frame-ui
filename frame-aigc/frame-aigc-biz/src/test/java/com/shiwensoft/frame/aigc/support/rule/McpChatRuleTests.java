package com.shiwensoft.frame.aigc.support.rule;

import cn.hutool.core.lang.Pair;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiMcpConfigEntity;
import com.shiwensoft.frame.aigc.mapper.AiMcpConfigMapper;
import com.shiwensoft.frame.aigc.support.provider.McpChatCancellation;
import com.shiwensoft.frame.aigc.support.provider.McpClientProvider;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.core.util.SpringContextHolder;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.response.PartialResponse;
import dev.langchain4j.model.chat.response.PartialResponseContext;
import dev.langchain4j.model.chat.response.StreamingHandle;
import dev.langchain4j.service.TokenStream;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.DefaultOAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthentication;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.Disposable;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.MCP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class McpChatRuleTests {

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = "test-token")
	void buildsMcpPromptWithOptionalAccessToken(String token) {
		AiMcpConfigMapper mapper = mock(AiMcpConfigMapper.class);
		ModelProvider models = mock(ModelProvider.class);
		when(mapper.selectList(any())).thenReturn(List.of());
		when(models.getAiStreamAssistant(any())).thenReturn(Pair.of(mock(StreamingChatModel.class), null));
		ChatMessageDTO message = new ChatMessageDTO();
		message.setContent("hello");
		message.setConversationId("conversation");
		PromptBuilder prompts = mock(PromptBuilder.class);
		when(prompts.doRender(eq(MCP), anyMap())).thenReturn("rendered prompt");
		var beans = new DefaultListableBeanFactory();
		beans.registerSingleton("promptBuilder", prompts);
		Object previousBeans = ReflectionTestUtils.getField(SpringContextHolder.class, "beanFactory");
		var previousSecurity = SecurityContextHolder.getContext();
		try {
			ReflectionTestUtils.setField(SpringContextHolder.class, "beanFactory", beans);
			SecurityContextHolder.setContext(SecurityContextHolder.createEmptyContext());
			if (token != null && !token.isEmpty()) {
				var principal = new DefaultOAuth2AuthenticatedPrincipal(Map.of("sub", "tester"), List.of());
				var accessToken = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, token, null, null);
				SecurityContextHolder.getContext()
					.setAuthentication(new BearerTokenAuthentication(principal, accessToken, List.of()));
			}
			McpChatRule rule = new McpChatRule(models, mapper, mock(McpClientProvider.class),
					id -> MessageWindowChatMemory.withMaxMessages(10));
			assertThat(rule.process(message)).isNotNull();
			ArgumentCaptor<Map<String, Object>> data = ArgumentCaptor.forClass(Map.class);
			verify(prompts).doRender(eq(MCP), data.capture());
			assertThat(data.getValue().get("accessToken")).isEqualTo(token == null ? "" : token);
		}
		finally {
			ReflectionTestUtils.setField(SpringContextHolder.class, "beanFactory", previousBeans);
			SecurityContextHolder.setContext(previousSecurity);
		}
	}

	@Test
	void rejectsWhenNoSelectedMcpIsEnabledBeforeCallingExternalServices() {
		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
				AiMcpConfigEntity.class);
		AiMcpConfigMapper mapper = mock(AiMcpConfigMapper.class);
		ModelProvider models = mock(ModelProvider.class);
		McpClientProvider clients = mock(McpClientProvider.class);
		ChatMessageDTO message = new ChatMessageDTO();
		ChatMessageDTO.ExtDetails details = new ChatMessageDTO.ExtDetails();
		details.setMcpId("123, 456");
		message.setExtDetails(details);
		McpChatRule rule = new McpChatRule(models, mapper, clients, null);
		assertThatThrownBy(() -> rule.process(message)).isInstanceOf(CheckedException.class)
			.hasMessage("指定 MCP 配置不存在或不可访问");
		ArgumentCaptor<Wrapper<AiMcpConfigEntity>> queryCaptor = ArgumentCaptor.forClass(Wrapper.class);
		verify(mapper).selectList(queryCaptor.capture());
		AbstractWrapper<?, ?, ?> query = (AbstractWrapper<?, ?, ?>) queryCaptor.getValue();
		assertThat(query.getSqlSegment()).contains("mcp_id IN", "mcp_enabled");
		assertThat(query.getParamNameValuePairs().values()).contains(123L, 456L, YesNoEnum.YES.getCode());
		verifyNoInteractions(models, clients);
	}

	@Test
	void disposingResponseFluxCancelsModelStreamAndReleasesResources() throws Exception {
		TokenStream tokenStream = mock(TokenStream.class, Answers.RETURNS_SELF);
		StreamingHandle streamingHandle = mock(StreamingHandle.class);
		AutoCloseable resource = mock(AutoCloseable.class);
		McpChatCancellation cancellation = new McpChatCancellation();
		cancellation.onClose(resource);
		McpChatRule rule = new McpChatRule(null, null, null, null);
		ArgumentCaptor<BiConsumer<PartialResponse, PartialResponseContext>> partialResponseCaptor = ArgumentCaptor
			.forClass(BiConsumer.class);

		Disposable subscription = rule.createResponseFlux(tokenStream, cancellation).subscribe();
		verify(tokenStream).onPartialResponseWithContext(partialResponseCaptor.capture());
		partialResponseCaptor.getValue()
			.accept(new PartialResponse("chunk"), new PartialResponseContext(streamingHandle));

		subscription.dispose();

		verify(streamingHandle).cancel();
		verify(resource).close();
		verify(tokenStream).start();
	}

}
