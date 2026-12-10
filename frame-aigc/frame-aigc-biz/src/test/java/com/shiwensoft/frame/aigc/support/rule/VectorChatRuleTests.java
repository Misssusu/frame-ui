package com.shiwensoft.frame.aigc.support.rule;

import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.dto.RagTraceEventDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.support.handler.rag.RagDocumentVisibilityResolver;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceContext;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.UnifiedRagStrategy;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.systemone.DecisionRoutingService;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.security.service.FrameUser;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.output.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VectorChatRuleTests {

	@Mock
	private DecisionRoutingService decisionRoutingService;

	@Mock
	private AiDatasetService aiDatasetService;

	@Mock
	private ModelProvider modelProvider;

	@Mock
	private RagDocumentVisibilityResolver visibilityResolver;

	@Mock
	private UnifiedRagStrategy standardQuestionAnswerStrategy;

	@Mock
	private UnifiedRagStrategy vectorRetrievalAugmentedGenerationStrategy;

	@Mock
	private DimensionAwareEmbeddingModel embeddingModel;

	private VectorChatRule rule;

	private final DocumentVisibilityScope visibilityScope = DocumentVisibilityScope.restrictedIds(List.of(100L));

	@BeforeEach
	void setUp() {
		rule = new VectorChatRule(aiDatasetService, modelProvider, decisionRoutingService, visibilityResolver,
				standardQuestionAnswerStrategy, vectorRetrievalAugmentedGenerationStrategy);
		org.mockito.Mockito.lenient().when(visibilityResolver.resolve(any())).thenReturn(visibilityScope);
	}

	@Test
	void multiDatasetRequestRejectsPartiallyAccessibleScopeBeforeRetrieval() {
		FrameUser user = mock(FrameUser.class);
		when(user.getId()).thenReturn(7L);
		AiDatasetEntity accessible = new AiDatasetEntity();
		accessible.setId(101L);
		when(aiDatasetService.listAccessibleDatasets(7L)).thenReturn(List.of(accessible));
		ChatMessageDTO message = new ChatMessageDTO();
		message.setContent("报销要求");
		message.setDatasetIds(List.of(101L, 102L));

		SecurityContext previous = SecurityContextHolder.getContext();
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
		SecurityContextHolder.setContext(context);
		try {
			assertThatThrownBy(() -> rule.process(message).collectList().block())
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("无权访问的知识库");
			assertThatThrownBy(() -> rule.recallMultipleDatasets(message).block())
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("无权访问的知识库");
			org.mockito.Mockito.verify(aiDatasetService, org.mockito.Mockito.times(2)).listAccessibleDatasets(7L);
			verifyNoInteractions(visibilityResolver, vectorRetrievalAugmentedGenerationStrategy,
					standardQuestionAnswerStrategy, modelProvider, decisionRoutingService);
		}
		finally {
			SecurityContextHolder.setContext(previous);
		}
	}

	@Test
	void processDoesNotInvokeVectorStrategyWhenStandardAnswerExists() {
		ChatMessageDTO chatMessageDTO = new ChatMessageDTO();
		chatMessageDTO.setDatasetId(10L);
		chatMessageDTO.setContent("你好");

		AiDatasetEntity dataset = new AiDatasetEntity();
		dataset.setId(10L);
		dataset.setEmbeddingModel("embedding-model");
		dataset.setStandardFlag(YesNoEnum.YES.getCode());

		Embedding queryEmbedding = Embedding.from(new float[] { 0.1F, 0.2F });
		when(aiDatasetService.getById(10L)).thenReturn(dataset);
		when(modelProvider.getEmbeddingModel("embedding-model")).thenReturn(embeddingModel);
		when(embeddingModel.embed("你好")).thenReturn(Response.from(queryEmbedding));
		when(standardQuestionAnswerStrategy.processChat(eq(queryEmbedding), eq(dataset), eq(chatMessageDTO),
				eq(visibilityScope)))
			.thenReturn(Flux.just(new AiMessageResultDTO("标准答案")));
		List<AiMessageResultDTO> results = rule.process(chatMessageDTO).collectList().block();

		assertThat(results).extracting(AiMessageResultDTO::getMessage).containsExactly("标准答案");
		verifyNoInteractions(vectorRetrievalAugmentedGenerationStrategy, decisionRoutingService);
	}

	@Test
	void processEmitsConfigAndEmbeddingStagesWhenBothTraceGatesAreEnabled() {
		ChatMessageDTO chatMessageDTO = createChatMessage(true);
		AiDatasetEntity dataset = createDataset(YesNoEnum.YES.getCode());
		Embedding queryEmbedding = Embedding.from(new float[] { 0.1F, 0.2F });

		when(aiDatasetService.getById(10L)).thenReturn(dataset);
		when(modelProvider.getEmbeddingModel("embedding-model")).thenReturn(embeddingModel);
		when(embeddingModel.embed("你好")).thenReturn(Response.from(queryEmbedding));
		when(vectorRetrievalAugmentedGenerationStrategy.processChat(eq(queryEmbedding), eq(dataset), eq(chatMessageDTO),
				any(RagTraceContext.class), eq(visibilityScope)))
			.thenReturn(Flux.just(new AiMessageResultDTO("向量答案")));

		List<AiMessageResultDTO> results = rule.process(chatMessageDTO).collectList().block();

		assertThat(results).isNotNull();
		assertThat(results.stream().map(AiMessageResultDTO::getTraceEvent).filter(java.util.Objects::nonNull).toList())
			.extracting(RagTraceEventDTO::getStage, RagTraceEventDTO::getStatus)
			.containsExactly(org.assertj.core.groups.Tuple.tuple("CONFIG", "STARTED"),
					org.assertj.core.groups.Tuple.tuple("CONFIG", "COMPLETED"),
					org.assertj.core.groups.Tuple.tuple("QUERY_EMBEDDING", "STARTED"),
					org.assertj.core.groups.Tuple.tuple("QUERY_EMBEDDING", "COMPLETED"));
		assertThat(results).extracting(AiMessageResultDTO::getMessage).contains("向量答案");
	}

	@Test
	void processDoesNotEmitTraceWhenDatasetSwitchIsDisabled() {
		ChatMessageDTO chatMessageDTO = createChatMessage(true);
		AiDatasetEntity dataset = createDataset(YesNoEnum.NO.getCode());
		Embedding queryEmbedding = Embedding.from(new float[] { 0.1F, 0.2F });

		when(aiDatasetService.getById(10L)).thenReturn(dataset);
		when(modelProvider.getEmbeddingModel("embedding-model")).thenReturn(embeddingModel);
		when(embeddingModel.embed("你好")).thenReturn(Response.from(queryEmbedding));
		when(vectorRetrievalAugmentedGenerationStrategy.processChat(queryEmbedding, dataset, chatMessageDTO,
				visibilityScope))
			.thenReturn(Flux.just(new AiMessageResultDTO("向量答案")));

		List<AiMessageResultDTO> results = rule.process(chatMessageDTO).collectList().block();

		assertThat(results).isNotNull();
		assertThat(results).allSatisfy(result -> assertThat(result.getTraceEvent()).isNull());
	}

	@Test
	void processDoesNotEmitTraceWhenCallerDoesNotRequestIt() {
		ChatMessageDTO chatMessageDTO = createChatMessage(false);
		AiDatasetEntity dataset = createDataset(YesNoEnum.YES.getCode());
		Embedding queryEmbedding = Embedding.from(new float[] { 0.1F, 0.2F });

		when(aiDatasetService.getById(10L)).thenReturn(dataset);
		when(modelProvider.getEmbeddingModel("embedding-model")).thenReturn(embeddingModel);
		when(embeddingModel.embed("你好")).thenReturn(Response.from(queryEmbedding));
		when(vectorRetrievalAugmentedGenerationStrategy.processChat(queryEmbedding, dataset, chatMessageDTO,
				visibilityScope))
			.thenReturn(Flux.just(new AiMessageResultDTO("向量答案")));

		List<AiMessageResultDTO> results = rule.process(chatMessageDTO).collectList().block();

		assertThat(results).isNotNull();
		assertThat(results).allSatisfy(result -> assertThat(result.getTraceEvent()).isNull());
	}

	@Test
	void processFallsBackToVectorStrategyAfterTracedStandardMiss() {
		ChatMessageDTO chatMessageDTO = createChatMessage(true);
		AiDatasetEntity dataset = createDataset(YesNoEnum.YES.getCode());
		dataset.setStandardFlag(YesNoEnum.YES.getCode());
		Embedding queryEmbedding = Embedding.from(new float[] { 0.1F, 0.2F });

		when(aiDatasetService.getById(10L)).thenReturn(dataset);
		when(modelProvider.getEmbeddingModel("embedding-model")).thenReturn(embeddingModel);
		when(embeddingModel.embed("你好")).thenReturn(Response.from(queryEmbedding));
		when(standardQuestionAnswerStrategy.processChat(eq(queryEmbedding), eq(dataset), eq(chatMessageDTO),
				any(RagTraceContext.class), eq(visibilityScope)))
			.thenReturn(Flux.empty());
		when(vectorRetrievalAugmentedGenerationStrategy.processChat(eq(queryEmbedding), eq(dataset), eq(chatMessageDTO),
				any(RagTraceContext.class), eq(visibilityScope)))
			.thenReturn(Flux.just(new AiMessageResultDTO("降级向量答案")));

		List<AiMessageResultDTO> results = rule.process(chatMessageDTO).collectList().block();

		assertThat(results).isNotNull();
		assertThat(results).extracting(AiMessageResultDTO::getMessage).contains("降级向量答案");
		verify(visibilityResolver).resolve(10L);
	}

	private ChatMessageDTO createChatMessage(boolean ragTraceRequested) {
		ChatMessageDTO chatMessageDTO = new ChatMessageDTO();
		chatMessageDTO.setDatasetId(10L);
		chatMessageDTO.setContent("你好");
		chatMessageDTO.getExtDetails().setRagTraceRequested(ragTraceRequested);
		return chatMessageDTO;
	}

	private AiDatasetEntity createDataset(String ragTraceFlag) {
		AiDatasetEntity dataset = new AiDatasetEntity();
		dataset.setId(10L);
		dataset.setEmbeddingModel("embedding-model");
		dataset.setStandardFlag(YesNoEnum.NO.getCode());
		dataset.setRagTraceFlag(ragTraceFlag);
		dataset.setTopK(3);
		dataset.setScore(40);
		return dataset;
	}

}
