package com.shiwensoft.frame.aigc.support.handler.rag.strategy.impl;

import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.dto.RagTraceEventDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiTerminologyEntity;
import com.shiwensoft.frame.aigc.mapper.AiTerminologyMapper;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import dev.langchain4j.data.document.Metadata;
import cn.hutool.extra.spring.SpringUtil;
import cn.hutool.core.lang.Pair;
import com.shiwensoft.frame.aigc.service.AiStreamAssistantService;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.util.SpringContextHolder;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.test.util.ReflectionTestUtils;
import com.shiwensoft.frame.aigc.service.AiDocumentService;
import com.shiwensoft.frame.aigc.service.AiSimilarQuestionGenerateService;
import com.shiwensoft.frame.aigc.service.AiSliceService;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.handler.rag.SynonymQueryExpander;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceContext;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceStages;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.systemone.RagDecisionService;
import com.shiwensoft.frame.aigc.support.systemone.DecisionRoutingService;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.junit.jupiter.api.Test;
import reactor.core.Disposable;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 向量检索增强生成策略的溯源行为测试。
 */
class VectorRetrievalAugmentedGenerationStrategyTests {

	@Test
	void multiDatasetRetrievalUsesEveryAllowedCollectionAndItsDocumentScope() {
		EmbeddingStoreService stores = mock(EmbeddingStoreService.class);
		ModelProvider models = mock(ModelProvider.class);
		AiDatasetEntity first = dataset();
		first.setTerminologyIds(null);
		first.setEmbeddingModel("model-a");
		AiDatasetEntity second = dataset();
		second.setId(2L);
		second.setCollectionName("second");
		second.setEmbeddingModel("model-b");
		second.setTerminologyIds(null);
		AiDatasetEntity denied = dataset();
		denied.setId(3L);
		denied.setCollectionName("denied");
		EmbeddingStore<TextSegment> firstStore = mock(EmbeddingStore.class);
		EmbeddingStore<TextSegment> secondStore = mock(EmbeddingStore.class);
		DimensionAwareEmbeddingModel firstModel = mock(DimensionAwareEmbeddingModel.class);
		DimensionAwareEmbeddingModel secondModel = mock(DimensionAwareEmbeddingModel.class);
		when(models.getEmbeddingModel("model-a")).thenReturn(firstModel);
		when(models.getEmbeddingModel("model-b")).thenReturn(secondModel);
		when(firstModel.embed(any(String.class)))
			.thenReturn(dev.langchain4j.model.output.Response.from(Embedding.from(new float[] { 1F })));
		when(secondModel.embed(any(String.class)))
			.thenReturn(dev.langchain4j.model.output.Response.from(Embedding.from(new float[] { 1F, 0F })));
		when(stores.embeddingStore("trace-test")).thenReturn(firstStore);
		when(stores.embeddingStore("second")).thenReturn(secondStore);
		when(firstStore.search(any())).thenReturn(new EmbeddingSearchResult<>(
				List.of(new EmbeddingMatch<>(0.95, "first", Embedding.from(new float[] { 1F }),
						TextSegment.from("报销流程", Metadata.from(Map.of("datasetId", "1")))))));
		when(secondStore.search(any())).thenReturn(new EmbeddingSearchResult<>(
				List.of(new EmbeddingMatch<>(0.85, "second", Embedding.from(new float[] { 1F, 0F }),
						TextSegment.from("发票要求", Metadata.from(Map.of("datasetId", "2")))))));
		VectorRetrievalAugmentedGenerationStrategy strategy = strategy(stores,
				new SynonymQueryExpander(mock(AiTerminologyMapper.class)), models, mock(AiSliceService.class));
		ChatMessageDTO message = request();
		message.setDatasetIds(List.of(1L, 2L, 3L));
		var scopes = Map.of(1L, DocumentVisibilityScope.unrestricted(), 2L,
				DocumentVisibilityScope.restrictedIds(List.of(20L)), 3L, DocumentVisibilityScope.denyAll());
		var recalled = strategy.recallMultipleDatasets(List.of(first, second, denied), message, scopes).block();
		assertThat(recalled).extracting(com.shiwensoft.frame.aigc.dto.AiSliceReCallDTO::getContent)
			.containsExactly("报销流程", "发票要求");
		first.setTopK(1);
		assertThat(strategy.recallMultipleDatasets(List.of(first, second, denied), message, scopes).block()).hasSize(1);
		first.setTopK(3);
		org.mockito.Mockito.clearInvocations(firstStore, secondStore);
		// 沿用当前 Mockito 模式，通过现有 Spring holder 注入生成依赖。
		ConfigurableListableBeanFactory beans = mock(ConfigurableListableBeanFactory.class);
		PromptBuilder prompts = mock(PromptBuilder.class);
		AiStreamAssistantService assistant = mock(AiStreamAssistantService.class);
		when(beans.getBean(ModelProvider.class)).thenReturn(models);
		when(beans.getBean(PromptBuilder.class)).thenReturn(prompts);
		when(beans.getBean(AiModelService.class)).thenReturn(mock(AiModelService.class));
		when(models.getAiStreamAssistant((String) null)).thenReturn(Pair.of(null, assistant));
		when(prompts.doRender(any(String.class), any(Map.class)))
			.thenAnswer(invocation -> invocation.<Map<String, Object>>getArgument(1)
				.getOrDefault("contents", "system")
				.toString());
		when(assistant.chatTokenStream(nullable(String.class), any(String.class), any(String.class)))
			.thenThrow(new IllegalStateException("generation reached"));
		Object oldSpringBeans = ReflectionTestUtils.getField(SpringUtil.class, "beanFactory");
		Object oldHolderBeans = ReflectionTestUtils.getField(SpringContextHolder.class, "beanFactory");
		ReflectionTestUtils.setField(SpringUtil.class, "beanFactory", beans);
		ReflectionTestUtils.setField(SpringContextHolder.class, "beanFactory", beans);
		try {
			assertThatThrownBy(() -> strategy.processMultiDatasetChat(List.of(first, second, denied), message,
					Map.of(1L, DocumentVisibilityScope.unrestricted(), 2L,
							DocumentVisibilityScope.restrictedIds(List.of(20L)), 3L, DocumentVisibilityScope.denyAll()))
				.collectList()
				.block()).isInstanceOf(IllegalStateException.class).hasMessage("generation reached");
			org.mockito.Mockito.verify(assistant).chatTokenStream(null, "system", "报销流程\r\n发票要求");
		}
		finally {
			ReflectionTestUtils.setField(SpringUtil.class, "beanFactory", oldSpringBeans);
			ReflectionTestUtils.setField(SpringContextHolder.class, "beanFactory", oldHolderBeans);
		}
		org.mockito.ArgumentCaptor<EmbeddingSearchRequest> query = org.mockito.ArgumentCaptor
			.forClass(EmbeddingSearchRequest.class);
		org.mockito.Mockito.verify(firstStore).search(query.capture());
		assertThat(query.getValue().queryEmbedding().vector()).hasSize(1);
		org.mockito.Mockito.verify(secondStore).search(query.capture());
		assertThat(query.getValue().queryEmbedding().vector()).hasSize(2);
		assertThat(query.getValue()
			.filter()
			.test(Metadata.from(Map.of("datasetId", "2", "type", "0", "documentId", "20")))).isTrue();
		assertThat(query.getValue()
			.filter()
			.test(Metadata.from(Map.of("datasetId", "2", "type", "0", "documentId", "21")))).isFalse();
		assertThat(query.getValue()
			.filter()
			.test(Metadata.from(Map.of("datasetId", "1", "type", "0", "documentId", "20")))).isFalse();
		org.mockito.Mockito.verify(stores, org.mockito.Mockito.never()).embeddingStore("denied");
		when(secondStore.search(any())).thenThrow(new IllegalStateException("second library unavailable"));
		assertThatThrownBy(() -> strategy.recallMultipleDatasets(List.of(first, second), message, scopes).block())
			.isInstanceOf(IllegalStateException.class)
			.hasMessage("second library unavailable");
	}

	@Test
	void denyAllReturnsEmptyAnswerWithoutQueryingVectorStoreOrSynonyms() {
		EmbeddingStoreService embeddingStoreService = mock(EmbeddingStoreService.class);
		AiTerminologyMapper terminologyMapper = mock(AiTerminologyMapper.class);
		ModelProvider modelProvider = mock(ModelProvider.class);
		VectorRetrievalAugmentedGenerationStrategy strategy = strategy(embeddingStoreService,
				new SynonymQueryExpander(terminologyMapper), modelProvider, mock(AiSliceService.class));

		List<AiMessageResultDTO> results = strategy
			.processChat(Embedding.from(new float[] { 0.1F }), dataset(), request(), DocumentVisibilityScope.denyAll())
			.collectList()
			.block();

		assertThat(results).hasSize(1);
		assertThat(results.get(0).getMessage()).isEqualTo("未检索到相关内容");
		verifyNoInteractions(embeddingStoreService, terminologyMapper, modelProvider);
	}

	@Test
	void processChatReportsSynonymDegradationAndKeepsPrimaryRecallAvailable() {
		EmbeddingStoreService embeddingStoreService = mock(EmbeddingStoreService.class);
		AiTerminologyMapper terminologyMapper = mock(AiTerminologyMapper.class);
		EmbeddingStore<TextSegment> embeddingStore = mock(EmbeddingStore.class);
		when(embeddingStoreService.embeddingStore("trace-test")).thenReturn(embeddingStore);
		when(embeddingStore.search(any(EmbeddingSearchRequest.class)))
			.thenReturn(new EmbeddingSearchResult<>(List.of()));
		when(terminologyMapper.selectList(any())).thenThrow(new IllegalStateException("database unavailable"));

		VectorRetrievalAugmentedGenerationStrategy strategy = new VectorRetrievalAugmentedGenerationStrategy(
				embeddingStoreService, mock(AiDocumentService.class), mock(AiSliceService.class),
				mock(AiSimilarQuestionGenerateService.class), new SynonymQueryExpander(terminologyMapper),
				mock(ModelProvider.class), new RagDecisionService(mock(DecisionRoutingService.class)));
		AiDatasetEntity dataset = new AiDatasetEntity();
		dataset.setId(1L);
		dataset.setCollectionName("trace-test");
		dataset.setScore(80);
		dataset.setTopK(3);
		dataset.setTerminologyIds(new Long[] { 1L });
		dataset.setWebSearchFlag("0");
		dataset.setEmptyDesc("未检索到相关内容");
		ChatMessageDTO request = new ChatMessageDTO();
		request.setContent("客户回款后财务多久入账？");

		RagTraceContext traceContext = RagTraceContext.create(true, 10L);
		List<RagTraceEventDTO> events = new java.util.concurrent.CopyOnWriteArrayList<>();
		Disposable subscription = traceContext.events().map(AiMessageResultDTO::getTraceEvent).subscribe(events::add);

		List<AiMessageResultDTO> results = strategy
			.processChat(Embedding.from(new float[] { 0.1F }), dataset, request, traceContext)
			.collectList()
			.block();
		traceContext.complete();
		subscription.dispose();

		assertThat(results).hasSize(1);
		assertThat(results.get(0).getMessage()).isEqualTo("未检索到相关内容");
		List<RagTraceEventDTO> expansionEvents = events.stream()
			.filter(event -> RagTraceStages.SYNONYM_EXPANSION.equals(event.getStage())
					&& "COMPLETED".equals(event.getStatus()))
			.toList();
		assertThat(expansionEvents).hasSize(1);
		RagTraceEventDTO expansionEvent = expansionEvents.get(0);
		assertThat(expansionEvent.getData()).containsEntry("degraded", true);
		@SuppressWarnings("unchecked")
		List<Map<String, String>> degradations = (List<Map<String, String>>) expansionEvent.getData()
			.get("degradations");
		assertThat(degradations).hasSize(1);
		assertThat(degradations.get(0)).containsEntry("code", "SYNONYM_DICTIONARY_UNAVAILABLE")
			.containsEntry("message", "同义词词典不可用，已仅使用原问题检索");
	}

	@Test
	void processChatReportsSynonymEmbeddingDegradationAndKeepsPrimaryRecallAvailable() {
		EmbeddingStoreService embeddingStoreService = mock(EmbeddingStoreService.class);
		AiTerminologyMapper terminologyMapper = mock(AiTerminologyMapper.class);
		ModelProvider modelProvider = mock(ModelProvider.class);
		DimensionAwareEmbeddingModel embeddingModel = mock(DimensionAwareEmbeddingModel.class);
		EmbeddingStore<TextSegment> embeddingStore = mock(EmbeddingStore.class);
		when(embeddingStoreService.embeddingStore("trace-test")).thenReturn(embeddingStore);
		when(embeddingStore.search(any(EmbeddingSearchRequest.class)))
			.thenReturn(new EmbeddingSearchResult<>(List.of()));
		when(terminologyMapper.selectList(any()))
			.thenReturn(List.of(terminology(1L, null, "回款"), terminology(2L, 1L, "到账")));
		when(modelProvider.getEmbeddingModel(null)).thenReturn(embeddingModel);
		when(embeddingModel.embedAll(any())).thenThrow(new IllegalStateException("embedding unavailable"));

		VectorRetrievalAugmentedGenerationStrategy strategy = strategy(embeddingStoreService,
				new SynonymQueryExpander(terminologyMapper), modelProvider, mock(AiSliceService.class));
		AiDatasetEntity dataset = dataset();
		ChatMessageDTO request = request();
		TraceCapture traceCapture = captureTrace();

		List<AiMessageResultDTO> results = strategy
			.processChat(Embedding.from(new float[] { 0.1F }), dataset, request, traceCapture.context())
			.collectList()
			.block();
		traceCapture.close();

		assertThat(results).hasSize(1);
		assertThat(results.get(0).getMessage()).isEqualTo("未检索到相关内容");
		assertDegradation(traceCapture.events(), RagTraceStages.SYNONYM_RETRIEVAL, "SYNONYM_EMBEDDING_FAILED",
				"同义词变体向量化失败，已仅保留原问题检索结果");
	}

	@Test
	void processChatReportsRerankDegradationBeforeContinuingWithDefaultOrder() {
		EmbeddingStoreService embeddingStoreService = mock(EmbeddingStoreService.class);
		AiTerminologyMapper terminologyMapper = mock(AiTerminologyMapper.class);
		ModelProvider modelProvider = mock(ModelProvider.class);
		AiSliceService aiSliceService = mock(AiSliceService.class);
		EmbeddingStore<TextSegment> embeddingStore = mock(EmbeddingStore.class);
		EmbeddingMatch<TextSegment> match = new EmbeddingMatch<>(0.9D, "embedding-1",
				Embedding.from(new float[] { 0.2F }), TextSegment.from("客户回款后，财务应在一个工作日内完成入账。"));
		when(embeddingStoreService.embeddingStore("trace-test")).thenReturn(embeddingStore);
		when(embeddingStore.search(any(EmbeddingSearchRequest.class)))
			.thenReturn(new EmbeddingSearchResult<>(List.of(match)));
		when(modelProvider.getRerankerModel("rerank-test"))
			.thenThrow(new IllegalStateException("reranker unavailable"));
		doThrow(new IllegalStateException("stop after rerank")).when(aiSliceService)
			.updateHitCount(any(), nullable(Long.class));

		VectorRetrievalAugmentedGenerationStrategy strategy = strategy(embeddingStoreService,
				new SynonymQueryExpander(terminologyMapper), modelProvider, aiSliceService);
		AiDatasetEntity dataset = dataset();
		dataset.setTerminologyIds(null);
		dataset.setRerankerModel("rerank-test");
		TraceCapture traceCapture = captureTrace();

		assertThatThrownBy(() -> strategy
			.processChat(Embedding.from(new float[] { 0.1F }), dataset, request(), traceCapture.context())
			.collectList()
			.block()).isInstanceOf(IllegalStateException.class).hasMessage("stop after rerank");
		traceCapture.close();

		assertDegradation(traceCapture.events(), RagTraceStages.RERANK, "RERANK_FAILED", "重排执行失败，已使用默认排序");
	}

	private static VectorRetrievalAugmentedGenerationStrategy strategy(EmbeddingStoreService embeddingStoreService,
			SynonymQueryExpander synonymQueryExpander, ModelProvider modelProvider, AiSliceService aiSliceService) {
		return new VectorRetrievalAugmentedGenerationStrategy(embeddingStoreService, mock(AiDocumentService.class),
				aiSliceService, mock(AiSimilarQuestionGenerateService.class), synonymQueryExpander, modelProvider,
				new RagDecisionService(mock(DecisionRoutingService.class)));
	}

	private static AiDatasetEntity dataset() {
		AiDatasetEntity dataset = new AiDatasetEntity();
		dataset.setId(1L);
		dataset.setCollectionName("trace-test");
		dataset.setScore(80);
		dataset.setTopK(3);
		dataset.setTerminologyIds(new Long[] { 1L });
		dataset.setWebSearchFlag("0");
		dataset.setEmptyDesc("未检索到相关内容");
		return dataset;
	}

	private static ChatMessageDTO request() {
		ChatMessageDTO request = new ChatMessageDTO();
		request.setContent("客户回款后财务多久入账？");
		return request;
	}

	private static AiTerminologyEntity terminology(Long termId, Long pid, String word) {
		AiTerminologyEntity entity = new AiTerminologyEntity();
		entity.setTermId(termId);
		entity.setPid(pid);
		entity.setWord(word);
		return entity;
	}

	private static TraceCapture captureTrace() {
		RagTraceContext context = RagTraceContext.create(true, 10L);
		List<RagTraceEventDTO> events = new java.util.concurrent.CopyOnWriteArrayList<>();
		Disposable subscription = context.events().map(AiMessageResultDTO::getTraceEvent).subscribe(events::add);
		return new TraceCapture(context, events, subscription);
	}

	@SuppressWarnings("unchecked")
	private static void assertDegradation(List<RagTraceEventDTO> events, String stage, String code, String message) {
		List<RagTraceEventDTO> completedEvents = events.stream()
			.filter(event -> stage.equals(event.getStage()) && "COMPLETED".equals(event.getStatus()))
			.toList();
		assertThat(completedEvents).hasSize(1);
		Map<String, Object> data = completedEvents.get(0).getData();
		assertThat(data).containsEntry("degraded", true);
		List<Map<String, String>> degradations = (List<Map<String, String>>) data.get("degradations");
		assertThat(degradations).hasSize(1);
		assertThat(degradations.get(0)).containsEntry("code", code).containsEntry("message", message);
	}

	private record TraceCapture(RagTraceContext context, List<RagTraceEventDTO> events, Disposable subscription) {

		private void close() {
			context.complete();
			subscription.dispose();
		}

	}

}
