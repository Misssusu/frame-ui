package com.shiwensoft.frame.aigc.support;

import com.shiwensoft.frame.aigc.mapper.AiChatRecordMapper;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.service.AiChatRecordService;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.service.ChatService;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.service.Mem0MemoryService;
import com.shiwensoft.frame.aigc.service.impl.AiChatRecordServiceImpl;
import com.shiwensoft.frame.aigc.service.impl.AiChatServiceImpl;
import com.shiwensoft.frame.aigc.support.a2a.AgentExecutionFacade;
import com.shiwensoft.frame.aigc.support.handler.rag.RagDocumentVisibilityResolver;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.UnifiedRagStrategy;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.impl.StandardQuestionAnswerStrategy;
import com.shiwensoft.frame.aigc.support.provider.ChatMemoryAdvisorProvider;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.rule.ILinkBotChatRule;
import org.junit.jupiter.api.Test;
import org.springframework.ai.session.SessionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class AiChatBeanDependencyTests {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withInitializer(context -> ((DefaultListableBeanFactory) context.getBeanFactory())
			.setAllowCircularReferences(false))
		.withBean(AiChatServiceImpl.class)
		.withBean(AiChatRecordServiceImpl.class)
		.withBean(ILinkBotChatRule.class)
		.withBean(StandardQuestionAnswerStrategy.class)
		.withBean(AiDatasetMapper.class, () -> mock(AiDatasetMapper.class))
		.withBean(AiChatRecordMapper.class, () -> mock(AiChatRecordMapper.class))
		.withBean(AiDatasetService.class, () -> mock(AiDatasetService.class))
		.withBean(EmbeddingStoreService.class, () -> mock(EmbeddingStoreService.class))
		.withBean(ModelProvider.class, () -> mock(ModelProvider.class))
		.withBean(RagDocumentVisibilityResolver.class, () -> mock(RagDocumentVisibilityResolver.class))
		.withBean(ChatMemoryAdvisorProvider.class, () -> mock(ChatMemoryAdvisorProvider.class))
		.withBean(SessionService.class, () -> mock(SessionService.class))
		.withBean(AgentExecutionFacade.class, () -> mock(AgentExecutionFacade.class))
		.withBean(Mem0MemoryService.class, () -> mock(Mem0MemoryService.class))
		.withBean("vectorRetrievalAugmentedGenerationStrategy", UnifiedRagStrategy.class,
				() -> mock(UnifiedRagStrategy.class));

	@Test
	void shouldCreateChatBeansWithoutCircularDependencies() {
		contextRunner.run(context -> {
			assertThat(context).hasNotFailed();
			assertThat(context).hasSingleBean(ChatService.class);
			assertThat(context).hasSingleBean(AiChatRecordService.class);
		});
	}

}
