package com.shiwensoft.frame.aigc.support.systemone;

import cn.hutool.core.lang.Pair;
import cn.hutool.extra.spring.SpringUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.entity.AiPromptTemplateEntity;
import com.shiwensoft.frame.aigc.service.AiPromptTemplateService;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.service.AiDataService;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.aigc.support.aippt.AipptPromptContract;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.dto.RagTraceEventDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.mapper.AiTerminologyMapper;
import com.shiwensoft.frame.aigc.service.AiDocumentService;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.service.AiSimilarQuestionGenerateService;
import com.shiwensoft.frame.aigc.service.AiSliceService;
import com.shiwensoft.frame.aigc.service.AiStreamAssistantService;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import com.shiwensoft.frame.aigc.support.handler.rag.SynonymQueryExpander;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.impl.VectorRetrievalAugmentedGenerationStrategy;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceContext;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceStages;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.util.SpringContextHolder;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.sun.net.httpserver.HttpServer;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.service.TokenStream;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Answers;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 通过本地 System One HTTP 服务验证实际协议、过滤后的生成输入与故障预算。 */
class RagDecisionServiceTests {

	private final AiModelService models = mock(AiModelService.class);

	private final AiModelEntity config = new AiModelEntity();

	private final AiPromptTemplateService templates = mock(AiPromptTemplateService.class);

	private final List<String> requests = new CopyOnWriteArrayList<>();

	private final ExecutorService httpExecutor = Executors.newCachedThreadPool();

	private RagDecisionService decisions;

	private HttpServer server;

	@BeforeEach
	void setUp() throws Exception {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.setExecutor(httpExecutor);
		server.createContext("/v1/systemone", exchange -> {
			String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			requests.add(request);
			var passages = JSONUtil.parseObj(request).getJSONObject("state").getJSONObject("passages");
			if (passages.containsValue("payment-error")) {
				byte[] error = "insufficient balance".getBytes(StandardCharsets.UTF_8);
				exchange.sendResponseHeaders(402, error.length);
				exchange.getResponseBody().write(error);
				exchange.close();
				return;
			}
			Map<String, Object> answers = new java.util.LinkedHashMap<>();
			passages.forEach((id, value) -> {
				String passage = value.toString();
				answers.put(id + "_contains_prompt_injection",
						Map.of("type", "noul", "noul", "injection".equals(passage) ? 0.99 : 0.01));
				answers.put(id + "_contradicts_query_premise",
						Map.of("type", "noul", "noul", "conflict".equals(passage) ? 0.99 : 0.01));
				answers.put(id + "_is_relevant", Map.of("type", "noul", "noul",
						List.of("conflict", "irrelevant").contains(passage) ? 0.1 : 0.9));
				answers.put(id + "_contains_answer_evidence", Map.of("type", "noul", "noul",
						List.of("no-evidence", "conflict").contains(passage) ? 0.1 : 0.9));
			});

			byte[] body = JSONUtil.toJsonStr(Map.of("answers", answers)).getBytes(StandardCharsets.UTF_8);
			try {
				exchange.getResponseHeaders().set("Content-Type", "application/json");
				exchange.sendResponseHeaders(200, body.length);
				exchange.getResponseBody().write(body);
			}
			finally {
				exchange.close();
			}
		});
		server.start();
		config.setId(7L);
		config.setProvider("TypeSafe");
		config.setApiKey("test-key");
		config.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
		config.setModelName("existing-decision-model");
		config.setModelType(ModelTypeEnums.DECISION.getType());
		config.setExtData("{\"scenes\":[\"rag\"]}");
		when(models.resolveRuntimeModel("dataset-decision", ModelTypeEnums.DECISION)).thenReturn(config);
		when(templates.getByCode(anyString())).thenAnswer(invocation -> {
			AiPromptTemplateEntity template = new AiPromptTemplateEntity();
			template.setCode(invocation.getArgument(0));
			template.setStatus("1");
			template.setTemplateType("STRING_TEMPLATE");
			template.setContent(
					"Persisted instruction for " + invocation.getArgument(0) + " targeting state.passages.{passageId}");
			return template;
		});
		DecisionRoutingService routing = new DecisionRoutingService(models, mock(AiDatasetService.class),
				mock(AiSkillsService.class), new PromptBuilder(templates, new AipptPromptContract()),
				mock(AiDataService.class), new AiKnowledgeProperties());
		decisions = new RagDecisionService(routing);
	}

	@AfterEach
	void tearDown() {
		server.stop(0);
		httpExecutor.shutdownNow();
		TenantContextHolder.clear();
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void filtersSingleAndMultiDatasetContextReferencesAndHitsWithoutChangingDisabledBehavior(boolean multiDataset) {
		List<EmbeddingMatch<TextSegment>> candidates = List.of(match(1, "evidence"), match(2, "conflict"),
				match(3, "injection"), match(4, "no-evidence"), match(5, "irrelevant"));
		// 即使模型旧配置包含 rag，未选择时也不调用模型。
		assertThat(decisions.filter(null, "原始问题", candidates, RagTraceContext.disabled()).block().matches())
			.isSameAs(candidates);
		assertThat(requests).isEmpty();
		verifyNoInteractions(templates, models);
		// 已选择时无需 rag 场景，也无需设为全局默认模型。
		config.setExtData("{\"scenes\":[]}");
		TenantContextHolder.setTenantId(11L);
		Thread caller = Thread.currentThread();
		when(models.resolveRuntimeModel("dataset-decision", ModelTypeEnums.DECISION)).thenAnswer(invocation -> {
			assertThat(Thread.currentThread()).isSameAs(caller);
			assertThat(TenantContextHolder.getTenantId()).isEqualTo(11L);
			return config;
		});
		EmbeddingStoreService stores = mock(EmbeddingStoreService.class);
		EmbeddingStore<TextSegment> firstStore = mock(EmbeddingStore.class);
		EmbeddingStore<TextSegment> secondStore = mock(EmbeddingStore.class);
		when(stores.embeddingStore("first")).thenReturn(firstStore);
		when(stores.embeddingStore("second")).thenReturn(secondStore);
		when(firstStore.search(any()))
			.thenReturn(new EmbeddingSearchResult<>(multiDataset ? candidates.subList(0, 1) : candidates));
		when(secondStore.search(any()))
			.thenReturn(new EmbeddingSearchResult<>(candidates.subList(1, candidates.size())));
		ModelProvider provider = mock(ModelProvider.class);
		DimensionAwareEmbeddingModel embedding = mock(DimensionAwareEmbeddingModel.class);
		when(provider.getEmbeddingModel("embedding")).thenReturn(embedding);
		when(embedding.embed(anyString())).thenReturn(Response.from(Embedding.from(new float[] { 1F })));
		AiDocumentService documents = mock(AiDocumentService.class);
		when(documents.getById(anyLong())).thenAnswer(invocation -> {
			AiDocumentEntity document = new AiDocumentEntity();
			document.setName("doc-" + invocation.getArgument(0));
			document.setFileUrl("file-" + invocation.getArgument(0));
			return document;
		});
		AiSliceService slices = mock(AiSliceService.class);
		VectorRetrievalAugmentedGenerationStrategy strategy = new VectorRetrievalAugmentedGenerationStrategy(stores,
				documents, slices, mock(AiSimilarQuestionGenerateService.class),
				new SynonymQueryExpander(mock(AiTerminologyMapper.class)), provider, decisions);
		AiStreamAssistantService assistant = mock(AiStreamAssistantService.class);
		TokenStream stream = mock(TokenStream.class, Answers.RETURNS_SELF);
		AtomicReference<Consumer<String>> partial = new AtomicReference<>();
		AtomicReference<Consumer<ChatResponse>> complete = new AtomicReference<>();
		doAnswer(invocation -> {
			partial.set(invocation.getArgument(0));
			return stream;
		}).when(stream).onPartialResponse(any());
		doAnswer(invocation -> {
			complete.set(invocation.getArgument(0));
			return stream;
		}).when(stream).onCompleteResponse(any());
		doAnswer(invocation -> {
			partial.get().accept("已找到依据");
			complete.get().accept(null);
			return null;
		}).when(stream).start();
		when(provider.getAiStreamAssistant((String) null)).thenReturn(Pair.of(null, assistant));
		when(assistant.chatTokenStream(nullable(String.class), anyString(), anyString())).thenReturn(stream);
		ConfigurableListableBeanFactory beans = mock(ConfigurableListableBeanFactory.class);
		PromptBuilder prompts = mock(PromptBuilder.class);
		when(beans.getBean(ModelProvider.class)).thenReturn(provider);
		when(beans.getBean(AiModelService.class)).thenReturn(models);
		when(beans.getBean(PromptBuilder.class)).thenReturn(prompts);
		when(prompts.doRender(anyString(), anyMap()))
			.thenAnswer(invocation -> invocation.<Map<String, Object>>getArgument(1)
				.getOrDefault("contents", "system")
				.toString());
		Object oldSpring = ReflectionTestUtils.getField(SpringUtil.class, "beanFactory");
		Object oldHolder = ReflectionTestUtils.getField(SpringContextHolder.class, "beanFactory");
		ReflectionTestUtils.setField(SpringUtil.class, "beanFactory", beans);
		ReflectionTestUtils.setField(SpringContextHolder.class, "beanFactory", beans);
		try {
			ChatMessageDTO message = new ChatMessageDTO();
			message.setContent("原始问题");
			AiDatasetEntity first = dataset(1L, "first");
			List<AiMessageResultDTO> results;
			if (multiDataset) {
				message.setDatasetIds(List.of(1L, 2L));
				results = strategy
					.processMultiDatasetChat(List.of(first, dataset(2L, "second")), message,
							Map.of(1L, DocumentVisibilityScope.unrestricted(), 2L,
									DocumentVisibilityScope.unrestricted()))
					.collectList()
					.block(Duration.ofSeconds(10));
			}
			else {
				results = strategy.processChat(Embedding.from(new float[] { 1F }), first, message)
					.collectList()
					.block(Duration.ofSeconds(10));
			}
			verify(assistant).chatTokenStream(null, "system", "evidence\r\nconflict");
			verify(slices).updateHitCount(List.of("embedding-1", "embedding-2"), 11L);
			assertThat(results.get(results.size() - 1).getExtLinks()).hasSize(2);
			verify(documents).getById(1L);
			verify(documents).getById(2L);
			verify(documents, never()).getById(3L);
			verify(documents, never()).getById(4L);
			verify(documents, never()).getById(5L);
			assertThat(requests).hasSize(multiDataset ? 2 : 1).allSatisfy(body -> {
				var json = JSONUtil.parseObj(body);
				assertThat(json.getStr("model")).isEqualTo("existing-decision-model");
				assertThat(json.getByPath("state.query")).isEqualTo("原始问题");
				var passages = json.getJSONObject("state").getJSONObject("passages");
				assertThat(json.getJSONObject("questions").size()).isEqualTo(passages.size() * 4);
				for (String id : passages.keySet()) {
					for (DecisionRoutingService.RagQuestion question : DecisionRoutingService.RagQuestion.values()) {
						assertThat(json.getByPath("questions." + id + "_" + question.name + ".instructions")).isEqualTo(
								"Persisted instruction for " + question.promptCode + " targeting state.passages." + id);
					}
				}
				assertThat(json.getByPath("questions.passage_0_contains_answer_evidence.criteria.true"))
					.isInstanceOf(String.class);
			});
			assertThat(requests.stream()
				.flatMap(body -> JSONUtil.parseObj(body)
					.getJSONObject("state")
					.getJSONObject("passages")
					.values()
					.stream())
				.toList()).containsExactly("evidence", "conflict", "injection", "no-evidence", "irrelevant");
			verify(models, never()).resolveDefaultDecisionModel();
			assertThat(candidates.get(0).embedded().metadata().toMap()).hasSize(2);
			if (multiDataset) {
				AiDatasetEntity unconfigured = dataset(2L, "second");
				unconfigured.setDecisionModel(null);
				strategy
					.processMultiDatasetChat(List.of(first, unconfigured), message,
							Map.of(1L, DocumentVisibilityScope.unrestricted(), 2L,
									DocumentVisibilityScope.unrestricted()))
					.collectList()
					.block(Duration.ofSeconds(10));
				verify(assistant).chatTokenStream(null, "system",
						"evidence\r\nconflict\r\ninjection\r\nno-evidence\r\nirrelevant");
				assertThat(requests).hasSize(3);
			}
			// 风险片段全部剔除时，即便开启联网也直接返回空提示，不生成答案或引用。
			first.setWebSearchFlag("1");
			when(firstStore.search(any())).thenReturn(new EmbeddingSearchResult<>(List.of(candidates.get(2))));
			message.setDatasetIds(null);
			List<AiMessageResultDTO> empty = strategy.processChat(Embedding.from(new float[] { 1F }), first, message)
				.collectList()
				.block(Duration.ofSeconds(10));
			assertThat(empty).hasSize(1);
			assertThat(empty.get(0).getMessage()).isEqualTo("没有证据");
			verify(assistant, times(multiDataset ? 2 : 1)).chatTokenStream(nullable(String.class), anyString(),
					anyString());
			verify(slices, times(multiDataset ? 2 : 1)).updateHitCount(anyList(), anyLong());
		}
		finally {
			ReflectionTestUtils.setField(SpringUtil.class, "beanFactory", oldSpring);
			ReflectionTestUtils.setField(SpringContextHolder.class, "beanFactory", oldHolder);
		}
	}

	@Test
	void failuresPropagateRegardlessOfFallbackSettingWithoutRetryingOrSplitting() {
		List<EmbeddingMatch<TextSegment>> candidates = List.of(match(1, "evidence"), match(2, "payment-error"));
		for (boolean fallback : List.of(true, false)) {
			config.setExtData("{\"scenes\":[\"rag\"],\"fallbackOnError\":" + fallback + "}");
			RagTraceContext trace = RagTraceContext.create(true, 1L);
			List<RagTraceEventDTO> events = new CopyOnWriteArrayList<>();
			var subscription = trace.events().map(AiMessageResultDTO::getTraceEvent).subscribe(events::add);
			try {
				assertThatThrownBy(() -> decisions.filter("dataset-decision", "原始问题", candidates, trace).block())
					.isInstanceOf(RuntimeException.class)
					.hasMessageContaining("insufficient balance");
				assertThat(events).anySatisfy(event -> assertThat(event.getStatus()).isEqualTo("FAILED"));
			}
			finally {
				trace.complete();
				subscription.dispose();
			}
		}
		assertThat(requests).hasSize(2);
		for (String budget : List.of("\"ragMaxCandidates\":1", "\"ragMaxInputChars\":1000")) {
			config.setExtData("{\"scenes\":[\"rag\"]," + budget + "}");
			List<EmbeddingMatch<TextSegment>> oversized = List.of(match(1, "evidence".repeat(200)),
					match(2, "conflict"));
			assertThatThrownBy(
					() -> decisions.filter("dataset-decision", "原始问题", oversized, RagTraceContext.disabled()).block())
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("超过配置");
		}
		assertThat(requests).hasSize(2);
	}

	@Test
	void unavailableSelectedModelFailsWithoutUsingGlobalDefault() {
		when(models.resolveRuntimeModel("missing", ModelTypeEnums.DECISION)).thenReturn(null);
		assertThatThrownBy(
				() -> decisions.filter("missing", "问题", List.of(match(1, "evidence")), RagTraceContext.disabled())
					.block())
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("决策模型不可用");
		verify(models, never()).resolveDefaultDecisionModel();
		assertThat(requests).isEmpty();
	}

	private static EmbeddingMatch<TextSegment> match(long id, String text) {
		return new EmbeddingMatch<>(0.9, "embedding-" + id, Embedding.from(new float[] { 1F }), TextSegment.from(text,
				Metadata.from(Map.of("documentId", Long.toString(id), "sliceId", Long.toString(id)))));
	}

	private static AiDatasetEntity dataset(Long id, String collection) {
		AiDatasetEntity dataset = new AiDatasetEntity();
		dataset.setId(id);
		dataset.setCollectionName(collection);
		dataset.setEmbeddingModel("embedding");
		dataset.setDecisionModel("dataset-decision");
		dataset.setTopK(5);
		dataset.setScore(50);
		dataset.setEmptyDesc("没有证据");
		dataset.setWebSearchFlag("0");
		return dataset;
	}

}
