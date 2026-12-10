package com.shiwensoft.frame.aigc.support.handler.rag.strategy.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.CharUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.NumberUtil;
import com.shiwensoft.frame.aigc.constant.DocumentTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallDTO;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import com.shiwensoft.frame.aigc.service.AiDocumentService;
import com.shiwensoft.frame.aigc.service.AiSimilarQuestionGenerateService;
import com.shiwensoft.frame.aigc.service.AiSliceService;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.handler.rag.SynonymQueryExpander;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.RagHelper;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.UnifiedRagStrategy;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceContext;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceStages;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.rule.ChatRule;
import com.shiwensoft.frame.aigc.support.systemone.RagDecisionService;
import com.shiwensoft.frame.aigc.support.util.ChatMessageContextHolder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.KNOWLEDGE_SYSTEM;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.KNOWLEDGE_USER;

/**
 * 向量检索增强生成策略实现
 * <p>
 * 实现基于向量检索的RAG功能，通过向量相似度搜索找到最相关的文档片段， 然后使用大模型生成答案，支持全文检索和重排序
 * </p>
 */
@Slf4j
@Component("vectorRetrievalAugmentedGenerationStrategy")
public class VectorRetrievalAugmentedGenerationStrategy implements UnifiedRagStrategy, ChatRule {

	private static final String HANDLER_TYPE = "Q2A_VECTOR";

	/**
	 * 未匹配提示比较时可忽略的收尾标点。
	 * <p>
	 * 兼容 knowledge-user 模板「请回复：{emptyDesc}。」及模型多输出的句号/问号等。 ASCII 点使用
	 * {@link StrUtil#C_DOT}（{@code StrPool}）；中文/全角及 !/? 等 {@code StrPool} 无常量，保留字面量。
	 */
	private static final char[] EMPTY_DESC_TRAILING_PUNCT = { '。', '．', StrUtil.C_DOT, '!', '！', '?', '？', '…' };

	private final EmbeddingStoreService embeddingStoreService;

	private final AiDocumentService aiDocumentService;

	private final AiSliceService aiSliceService;

	private final AiSimilarQuestionGenerateService similarQuestionGenerateService;

	private final SynonymQueryExpander synonymQueryExpander;

	private final ModelProvider modelProvider;

	private final RagDecisionService ragDecisionService;

	/**
	 * 组合召回、决策过滤和回答所需依赖；所有参数均非 null。
	 * @param embeddingStoreService 向量库访问
	 * @param aiDocumentService 引用文档读取
	 * @param aiSliceService 切片命中统计
	 * @param similarQuestionGenerateService 相似问题生成
	 * @param synonymQueryExpander 同义词查询扩展
	 * @param modelProvider 向量、重排与生成模型提供者
	 * @param ragDecisionService 使用知识库所选决策模型的可选片段过滤编排
	 */
	public VectorRetrievalAugmentedGenerationStrategy(EmbeddingStoreService embeddingStoreService,
			AiDocumentService aiDocumentService, AiSliceService aiSliceService,
			AiSimilarQuestionGenerateService similarQuestionGenerateService, SynonymQueryExpander synonymQueryExpander,
			ModelProvider modelProvider, RagDecisionService ragDecisionService) {
		this.embeddingStoreService = embeddingStoreService;
		this.aiDocumentService = aiDocumentService;
		this.aiSliceService = aiSliceService;
		this.similarQuestionGenerateService = similarQuestionGenerateService;
		this.synonymQueryExpander = synonymQueryExpander;
		this.modelProvider = modelProvider;
		this.ragDecisionService = ragDecisionService;
	}

	@Override
	public boolean supports(String handlerType) {
		return HANDLER_TYPE.equals(handlerType);
	}

	/**
	 * 执行不带溯源、且不追加文档权限过滤的向量检索增强生成。
	 * @param queryEmbedding 用户问题的向量表示
	 * @param dataset 当前知识库配置
	 * @param chatMessageDTO 用户问题和会话上下文
	 * @return 回答结果流
	 */
	@Override
	public Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
			ChatMessageDTO chatMessageDTO) {
		return processChat(queryEmbedding, dataset, chatMessageDTO, RagTraceContext.disabled(),
				DocumentVisibilityScope.unrestricted());
	}

	/**
	 * 使用请求开始时固定的文档可见范围执行向量检索增强生成。
	 * @param queryEmbedding 用户问题的向量表示
	 * @param dataset 当前知识库配置
	 * @param chatMessageDTO 用户问题和会话上下文
	 * @param visibilityScope 本次请求的文档可见范围快照，不能为空
	 * @return 回答结果流
	 * @throws NullPointerException 当文档可见范围为 {@code null} 时抛出
	 */
	@Override
	public Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
			ChatMessageDTO chatMessageDTO, DocumentVisibilityScope visibilityScope) {
		return processChat(queryEmbedding, dataset, chatMessageDTO, RagTraceContext.disabled(), visibilityScope);
	}

	/**
	 * 执行带实时溯源的向量检索增强生成。
	 * <p>
	 * 主检索失败会终止响应；同义词扩展、补召回或重排失败时保留原有降级结果， 并在对应完成事件中写入 {@code degraded} 与脱敏的
	 * {@code degradations}。
	 * </p>
	 * @param queryEmbedding 用户问题的向量表示
	 * @param dataset 当前知识库配置
	 * @param chatMessageDTO 用户问题和会话上下文
	 * @param traceContext 当前请求的内存溯源上下文
	 * @return 回答结果流；溯源事件由 {@code traceContext.events()} 单独输出
	 */
	@Override
	public Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
			ChatMessageDTO chatMessageDTO, RagTraceContext traceContext) {
		return processChat(queryEmbedding, dataset, chatMessageDTO, traceContext,
				DocumentVisibilityScope.unrestricted());
	}

	/**
	 * 使用文档可见范围快照执行带实时溯源的向量检索增强生成。
	 * <p>
	 * 禁止召回时返回空检索结果；同义词扩展、补召回或重排失败时保留原有降级结果。
	 * </p>
	 * @param queryEmbedding 用户问题的向量表示
	 * @param dataset 当前知识库配置
	 * @param chatMessageDTO 用户问题和会话上下文
	 * @param traceContext 当前请求的内存溯源上下文
	 * @param visibilityScope 本次请求的文档可见范围快照，不能为空
	 * @return 回答结果流；溯源事件由 {@code traceContext.events()} 单独输出
	 * @throws NullPointerException 当文档可见范围为 {@code null} 时抛出
	 */
	@Override
	public Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
			ChatMessageDTO chatMessageDTO, RagTraceContext traceContext, DocumentVisibilityScope visibilityScope) {
		return Flux.defer(() -> {
			log.debug("使用向量检索增强生成策略处理查询: {}", chatMessageDTO.getContent());

			List<EmbeddingMatch<TextSegment>> vectorMatches = performVectorSearch(chatMessageDTO.getContent(),
					queryEmbedding, dataset, traceContext, visibilityScope);

			return answerMatches(dataset, chatMessageDTO, vectorMatches, traceContext);
		});
	}

	/**
	 * 对所有已授权知识库分别向量化、召回并按各库的决策模型过滤，再统一重排并生成一次回答。
	 * <p>
	 * DENY_ALL 范围跳过召回；其他库均参与检索，不因单库命中提前结束。 首库提供最终重排模型、合并后的 TopK
	 * 及回答兜底配置；不执行单库标准答案直返，也不输出逐库溯源事件。 调用方负责知识库授权和范围快照，订阅前不得修改参数。
	 * @param datasets 非 null、非空且元素非 null 的已授权知识库列表，ID 已去重，按请求顺序排列
	 * @param message 非 null 当前消息，包含问题、会话标识及完整 datasetIds
	 * @param scopes 非 null 文档可见范围快照，必须包含全部知识库 ID 且值均非 null
	 * @return 订阅时执行检索和生成的响应流；空召回使用首库兜底，检索或生成异常通过错误流报告
	 * @throws NullPointerException 订阅时参数、知识库元素或所需范围为 null，通过错误流报告
	 * @throws IndexOutOfBoundsException 订阅时 datasets 为空，通过错误流报告
	 */
	@Override
	public Flux<AiMessageResultDTO> processMultiDatasetChat(List<AiDatasetEntity> datasets, ChatMessageDTO message,
			Map<Long, DocumentVisibilityScope> scopes) {
		return recallMultiDatasetMatches(datasets, message, scopes)
			.flatMapMany(merged -> answerDecisionResult(datasets.get(0), message, merged, RagTraceContext.disabled()));
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * 跳过 DENY_ALL 范围；各库召回和决策过滤后按名次交错合并，再复用首库的重排与 TopK。
	 * 重排模型失败沿用已有默认排序降级，文档名称按最终结果批量读取。此方法不重复进行知识库授权。 参数使用、检索和结果组装发生于订阅阶段，产生的异常通过错误信号传播。
	 */
	@Override
	public Mono<List<AiSliceReCallDTO>> recallMultipleDatasets(List<AiDatasetEntity> datasets, ChatMessageDTO message,
			Map<Long, DocumentVisibilityScope> scopes) {
		return recallMultiDatasetMatches(datasets, message, scopes).map(result -> {
			if (result.matches().isEmpty()) {
				return List.of();
			}
			AiDatasetEntity first = datasets.get(0);
			List<Content> ranked = RagHelper
				.rerankSearchResults(first, message.getContent(), result.matches(), modelProvider,
						(code, detail) -> log.warn("联合召回重排降级: {} {}", code, detail))
				.stream()
				.limit(first.getTopK())
				.toList();
			List<Long> documentIds = ranked.stream()
				.map(content -> content.textSegment().metadata().getLong(AiSliceEntity.Fields.documentId))
				.filter(Objects::nonNull)
				.distinct()
				.toList();
			Map<Long, String> names = new LinkedHashMap<>();
			if (!documentIds.isEmpty()) {
				for (AiDocumentEntity document : aiDocumentService.listByIds(documentIds)) {
					names.put(document.getId(), document.getName());
				}
			}
			return ranked.stream().map(content -> {
				TextSegment segment = content.textSegment();
				AiSliceReCallDTO dto = new AiSliceReCallDTO();
				dto.setSliceId(segment.metadata().getLong(AiSliceEntity.Fields.sliceId));
				dto.setDocumentId(segment.metadata().getLong(AiSliceEntity.Fields.documentId));
				dto.setDocumentName(names.get(dto.getDocumentId()));
				dto.setContent(segment.text());
				dto.setMetadata(segment.metadata().toString());
				result.matches()
					.stream()
					.filter(match -> match.embedded().equals(segment))
					.findFirst()
					.ifPresent(match -> dto.setScore(NumberUtil.formatPercent(match.score(), 4)));
				return dto;
			}).toList();
		});
	}

	private Mono<RagDecisionService.Result> recallMultiDatasetMatches(List<AiDatasetEntity> datasets,
			ChatMessageDTO message, Map<Long, DocumentVisibilityScope> scopes) {
		return Mono.defer(() -> {
			List<Mono<RagDecisionService.Result>> recalls = new ArrayList<>();
			for (AiDatasetEntity dataset : datasets) {
				DocumentVisibilityScope scope = Objects.requireNonNull(scopes.get(dataset.getId()));
				if (scope.mode() == DocumentVisibilityScope.Mode.DENY_ALL) {
					continue;
				}
				Embedding embedding = modelProvider.getEmbeddingModel(dataset.getEmbeddingModel())
					.embed(message.getContent())
					.content();
				List<EmbeddingMatch<TextSegment>> matches = performVectorSearch(message.getContent(), embedding,
						dataset, RagTraceContext.disabled(), scope);
				recalls.add(ragDecisionService.filter(dataset.getDecisionModel(), message.getContent(),
						RagHelper.mergeSearchResults(matches), RagTraceContext.disabled()));
			}
			return Flux.concat(recalls).collectList().map(results -> {
				// 不直接比较不同向量模型的分数，按各库过滤后的名次交错合并，再统一重排。
				List<EmbeddingMatch<TextSegment>> matches = new ArrayList<>();
				int maxSize = results.stream().mapToInt(result -> result.matches().size()).max().orElse(0);
				for (int rank = 0; rank < maxSize; rank++) {
					for (RagDecisionService.Result result : results) {
						if (rank < result.matches().size()) {
							matches.add(result.matches().get(rank));
						}
					}
				}
				RagDecisionService.Result merged = new RagDecisionService.Result(
						results.stream().anyMatch(RagDecisionService.Result::enabled),
						RagHelper.mergeSearchResults(matches),
						results.stream().anyMatch(RagDecisionService.Result::blockWebFallback));
				return merged;
			});
		});
	}

	private Flux<AiMessageResultDTO> answerMatches(AiDatasetEntity dataset, ChatMessageDTO chatMessageDTO,
			List<EmbeddingMatch<TextSegment>> vectorMatches, RagTraceContext traceContext) {
		traceContext.started(RagTraceStages.MERGE_DEDUP);
		List<EmbeddingMatch<TextSegment>> allMatches = RagHelper.mergeSearchResults(vectorMatches);
		traceContext.completed(RagTraceStages.MERGE_DEDUP, Map.of("inputCount", vectorMatches.size(), "resultCount",
				allMatches.size(), "candidates", RagTraceContext.candidates(allMatches)));

		if (RagHelper.isEmpty(allMatches)) {
			log.debug("未找到匹配的文档片段");
			Long recordId = null;
			if (Objects.nonNull(ChatMessageContextHolder.get())) {
				recordId = ChatMessageContextHolder.get().getMessageKey();
			}
			return RagHelper.handleEmptyResult(dataset, chatMessageDTO, recordId, traceContext);
		}

		return ragDecisionService
			.filter(dataset.getDecisionModel(), chatMessageDTO.getContent(), allMatches, traceContext)
			.flatMapMany(result -> answerDecisionResult(dataset, chatMessageDTO, result, traceContext));
	}

	private Flux<AiMessageResultDTO> answerDecisionResult(AiDatasetEntity dataset, ChatMessageDTO chatMessageDTO,
			RagDecisionService.Result result, RagTraceContext traceContext) {
		if (CollUtil.isEmpty(result.matches())) {
			// 风险过滤导致空结果时不把请求自动交给未经该过滤的联网内容。
			if (result.blockWebFallback()) {
				return Flux.just(new AiMessageResultDTO(dataset.getEmptyDesc()));
			}
			Long recordId = ChatMessageContextHolder.get() == null ? null
					: ChatMessageContextHolder.get().getMessageKey();
			return RagHelper.handleEmptyResult(dataset, chatMessageDTO, recordId, traceContext);
		}
		return answerFilteredMatches(dataset, chatMessageDTO, result.matches(), traceContext, result.enabled());
	}

	private Flux<AiMessageResultDTO> answerFilteredMatches(AiDatasetEntity dataset, ChatMessageDTO chatMessageDTO,
			List<EmbeddingMatch<TextSegment>> allMatches, RagTraceContext traceContext, boolean decisionEnabled) {
		traceContext.started(RagTraceStages.RERANK, Map.of("enabled", StrUtil.isNotBlank(dataset.getRerankerModel())));
		List<Map<String, String>> rerankDegradations = new ArrayList<>();
		List<Content> rerankedContent = RagHelper.rerankSearchResults(dataset, chatMessageDTO.getContent(), allMatches,
				modelProvider, (code, message) -> rerankDegradations.add(Map.of("code", code, "message", message)));
		Map<String, Object> rerankData = new LinkedHashMap<>();
		rerankData.put("enabled", StrUtil.isNotBlank(dataset.getRerankerModel()));
		rerankData.put("model", dataset.getRerankerModel());
		appendDegradationData(rerankData, rerankDegradations);
		rerankData.put("candidates", RagTraceContext.rerankedCandidates(allMatches,
				rerankedContent.stream().map(Content::textSegment).toList()));
		traceContext.completed(RagTraceStages.RERANK, rerankData);

		if (decisionEnabled || chatMessageDTO.getDatasetIds() != null) {
			// 启用决策或多库合并后统一限制上下文，引用及命中统计只包含最终保留的片段。
			rerankedContent = rerankedContent.stream().limit(dataset.getTopK()).toList();
			List<TextSegment> selected = rerankedContent.stream().map(Content::textSegment).toList();
			allMatches = allMatches.stream().filter(match -> selected.contains(match.embedded())).toList();
		}
		if (decisionEnabled && CollUtil.isEmpty(rerankedContent)) {
			Long recordId = ChatMessageContextHolder.get() == null ? null
					: ChatMessageContextHolder.get().getMessageKey();
			return RagHelper.handleEmptyResult(dataset, chatMessageDTO, recordId, traceContext);
		}
		updateHitCount(allMatches);

		return generateAnswerWithReferences(dataset, chatMessageDTO, rerankedContent, allMatches, traceContext);
	}

	/**
	 * 执行向量相似度搜索（含同义变体补召回）
	 */
	private List<EmbeddingMatch<TextSegment>> performVectorSearch(String queryText, Embedding queryEmbedding,
			AiDatasetEntity dataset, RagTraceContext traceContext, DocumentVisibilityScope visibilityScope) {

		traceContext.started(RagTraceStages.PRIMARY_RETRIEVAL,
				Map.of("topK", dataset.getTopK(), "minScore", dataset.getScore() / 100D));
		if (visibilityScope.mode() == DocumentVisibilityScope.Mode.DENY_ALL) {
			traceContext.completed(RagTraceStages.PRIMARY_RETRIEVAL, Map.of("resultCount", 0, "candidates", List.of()));
			return List.of();
		}
		EmbeddingStore<TextSegment> embeddingStore;
		List<EmbeddingMatch<TextSegment>> primaryMatches;
		try {
			embeddingStore = embeddingStoreService.embeddingStore(dataset.getCollectionName());
			EmbeddingSearchRequest searchRequest = RagHelper.buildSearchRequest(queryText, queryEmbedding, dataset,
					DocumentTypeEnums.ANSWER.getType(), null, null, embeddingStore, visibilityScope);
			EmbeddingSearchResult<TextSegment> searchResult = embeddingStore.search(searchRequest);
			primaryMatches = new ArrayList<>(searchResult.matches());
			traceContext.completed(RagTraceStages.PRIMARY_RETRIEVAL, Map.of("resultCount", primaryMatches.size(),
					"candidates", RagTraceContext.candidates(primaryMatches)));
		}
		catch (RuntimeException exception) {
			traceContext.failed(RagTraceStages.PRIMARY_RETRIEVAL, "VECTOR_RETRIEVAL_FAILED", "向量检索失败");
			throw exception;
		}

		traceContext.started(RagTraceStages.SYNONYM_EXPANSION);
		List<Map<String, String>> expansionDegradations = new ArrayList<>();
		List<SynonymQueryExpander.ExpandedQuery> expandedQueries;
		try {
			expandedQueries = synonymQueryExpander.expand(queryText, dataset.getTerminologyIds(),
					(code, message) -> expansionDegradations.add(Map.of("code", code, "message", message)));
			Map<String, Object> expansionData = new LinkedHashMap<>();
			expansionData.put("enabled", ArrayUtil.isNotEmpty(dataset.getTerminologyIds()));
			expansionData.put("queries", expandedQueries);
			appendDegradationData(expansionData, expansionDegradations);
			traceContext.completed(RagTraceStages.SYNONYM_EXPANSION, expansionData);
		}
		catch (RuntimeException exception) {
			traceContext.failed(RagTraceStages.SYNONYM_EXPANSION, "SYNONYM_EXPANSION_FAILED", "同义词扩展失败");
			throw exception;
		}

		traceContext.started(RagTraceStages.SYNONYM_RETRIEVAL,
				Map.of("variantCount", Math.max(0, expandedQueries.size() - 1)));
		List<Map<String, String>> retrievalDegradations = new ArrayList<>();
		try {
			DimensionAwareEmbeddingModel embeddingModel = modelProvider.getEmbeddingModel(dataset.getEmbeddingModel());
			List<EmbeddingMatch<TextSegment>> mergedMatches = RagHelper.mergeSynonymRecall(primaryMatches,
					expandedQueries, embeddingModel, dataset, DocumentTypeEnums.ANSWER.getType(), null, embeddingStore,
					visibilityScope,
					(code, message) -> retrievalDegradations.add(Map.of("code", code, "message", message)));
			Map<String, Object> retrievalData = new LinkedHashMap<>();
			retrievalData.put("resultCount", mergedMatches.size());
			retrievalData.put("candidates", RagTraceContext.candidates(mergedMatches));
			appendDegradationData(retrievalData, retrievalDegradations);
			traceContext.completed(RagTraceStages.SYNONYM_RETRIEVAL, retrievalData);
			return mergedMatches;
		}
		catch (RuntimeException exception) {
			traceContext.failed(RagTraceStages.SYNONYM_RETRIEVAL, "SYNONYM_RETRIEVAL_FAILED", "同义词补召回失败");
			throw exception;
		}
	}

	private static void appendDegradationData(Map<String, Object> data, List<Map<String, String>> degradations) {
		boolean degraded = CollUtil.isNotEmpty(degradations);
		data.put("degraded", degraded);
		if (degraded) {
			data.put("degradations", degradations);
		}
	}

	/**
	 * 更新命中计数
	 */
	private void updateHitCount(List<EmbeddingMatch<TextSegment>> embeddingMatches) {
		List<String> embeddingIds = RagHelper.extractEmbeddingIds(embeddingMatches);
		if (!embeddingIds.isEmpty()) {
			aiSliceService.updateHitCount(embeddingIds, TenantContextHolder.getTenantId());
		}
	}

	/**
	 * 生成答案并附加参考资料
	 */
	private Flux<AiMessageResultDTO> generateAnswerWithReferences(AiDatasetEntity dataset,
			ChatMessageDTO chatMessageDTO, List<Content> rerankedContent,
			List<EmbeddingMatch<TextSegment>> embeddingMatches, RagTraceContext traceContext) {
		// 主回复：基于 rerank 后的内容片段生成流式回答
		List<String> contentTexts = rerankedContent.stream().map(Content::textSegment).map(TextSegment::text).toList();
		boolean needSimilarQuestions = YesNoEnum.YES.getCode().equals(dataset.getSimilarQuestionFlag());

		if (needSimilarQuestions) {
			similarQuestionGenerateService.generateSimilarQuestions(chatMessageDTO, contentTexts);
		}

		// 参考资料链接构建（可能涉及 DB/IO，放到 boundedElastic；失败兜底为空列表）
		Mono<List<AiMessageResultDTO.ExtLink>> extLinksMono = Mono
			.fromCallable(() -> RagHelper.buildReferenceLinks(embeddingMatches, aiDocumentService))
			.subscribeOn(Schedulers.boundedElastic())
			.onErrorReturn(Collections.emptyList())
			.cache();

		Map<String, Object> generationData = new LinkedHashMap<>();
		generationData.put("model", chatMessageDTO.getModelName());
		generationData.put("promptCodes", List.of(KNOWLEDGE_SYSTEM, KNOWLEDGE_USER));
		generationData.put("inputCandidates",
				RagTraceContext
					.rerankedCandidates(embeddingMatches, rerankedContent.stream().map(Content::textSegment).toList())
					.stream()
					.filter(candidate -> Objects.nonNull(candidate.getRerankRank()))
					.sorted(java.util.Comparator.comparingInt(candidate -> candidate.getRerankRank()))
					.toList());
		traceContext.started(RagTraceStages.LLM_GENERATION, generationData);

		Flux<AnswerStreamState> answerStates = RagHelper.summaryResult(dataset, chatMessageDTO, contentTexts)
			.scan(AnswerStreamState.initial(), AnswerStreamState::append)
			.skip(1)
			.doOnError(error -> traceContext.failed(RagTraceStages.LLM_GENERATION, "LLM_GENERATION_FAILED", "大模型生成失败"));

		return Flux.defer(() -> {
			// 预热引用资料构建：确保它立即启动，同时不会阻塞主回复流的订阅与推送
			Disposable refsWarmup = extLinksMono.subscribe();
			return answerStates.concatMap(state -> {
				if (!state.result().isFinish()) {
					return Mono.just(state.result());
				}

				return extLinksMono.map(extLinks -> {
					boolean emptyAnswer = isEmptyAnswer(state.answer(), dataset.getEmptyDesc());
					AiMessageResultDTO finalResult = new AiMessageResultDTO();
					finalResult.setMessage(StrUtil.EMPTY);
					finalResult.setExtLinks(emptyAnswer ? Collections.emptyList() : extLinks);
					finalResult.setFinish(true);

					traceContext.completed(RagTraceStages.LLM_GENERATION,
							Map.of("outcome", emptyAnswer ? "MODEL_REJECT" : "ANSWERED"));
					return finalResult;
				});
			}).doFinally(signalType -> {
				refsWarmup.dispose();
			});
		});
	}

	/**
	 * 判断模型是否返回了知识库配置的未匹配提示。
	 * <p>
	 * 判定策略：对 answer / emptyDesc 做同一套规范化后再全文相等比较， <b>不是</b>绝对字面一致，也不是包含/模糊匹配。规范化依赖 Hutool：
	 * <ul>
	 * <li>{@link StrUtil#trim} 去首尾空白（含换行）</li>
	 * <li>{@link StrUtil#unWrap} +
	 * {@link CharUtil#DOUBLE_QUOTES}/{@link CharUtil#SINGLE_QUOTE} 剥离外层引号</li>
	 * <li>{@link ArrayUtil#contains} + {@link StrUtil#subPre} 反复去掉常见收尾标点（含
	 * {@link StrUtil#C_DOT}），兼容模板「请回复：{emptyDesc}。」</li>
	 * </ul>
	 * 不做 {@link StrUtil#cleanBlank}（去掉全部空白）或 contains 判断，避免误伤正常回答。
	 * <p>
	 * Hutool 无「空答/未匹配提示」专用 API；本方法为业务侧对上述原语的组合。
	 * @param answer 模型完整回答（通常为流式 chunk 拼接结果）
	 * @param emptyDesc 知识库未匹配提示；blank 时恒为 false
	 * @return true 表示规范化后与 emptyDesc 等价，可视为模型判定现有资料无法回答
	 */
	private static boolean isEmptyAnswer(String answer, String emptyDesc) {
		if (StrUtil.hasBlank(answer, emptyDesc)) {
			return false;
		}

		String normalizedAnswer = normalizeEmptyDescCandidate(answer);
		String normalizedEmptyDesc = normalizeEmptyDescCandidate(emptyDesc);
		return StrUtil.isAllNotBlank(normalizedAnswer, normalizedEmptyDesc)
				&& StrUtil.equals(normalizedAnswer, normalizedEmptyDesc);
	}

	/**
	 * 规范化未匹配提示候选文本，供 {@link #isEmptyAnswer} 比较使用。
	 * @param text 原始回答或 emptyDesc
	 * @return 去空白、外层引号与收尾标点后的文本
	 */
	private static String normalizeEmptyDescCandidate(String text) {
		String value = StrUtil.trim(text);
		if (StrUtil.isEmpty(value)) {
			return value;
		}

		// unWrap：仅当首尾成对包装时剥离，否则原样返回
		value = StrUtil.unWrap(value, CharUtil.DOUBLE_QUOTES);
		value = StrUtil.unWrap(value, CharUtil.SINGLE_QUOTE);
		value = StrUtil.unWrap(value, '“', '”');
		value = StrUtil.unWrap(value, '‘', '’');
		value = StrUtil.trim(value);

		while (StrUtil.isNotEmpty(value)
				&& ArrayUtil.contains(EMPTY_DESC_TRAILING_PUNCT, value.charAt(value.length() - 1))) {
			value = StrUtil.trim(StrUtil.subPre(value, value.length() - 1));
		}
		return value;
	}

	/**
	 * 流式回答累计状态。
	 * <p>
	 * 保存当前待透传结果及截至当前的完整回答，供结束帧判断是否展示参考资料； 不负责修改上游消息或构建参考资料。
	 *
	 * @param result 当前流式结果
	 * @param answer 截至当前已累计的回答正文
	 */
	private record AnswerStreamState(AiMessageResultDTO result, String answer) {

		private static AnswerStreamState initial() {
			return new AnswerStreamState(null, StrUtil.EMPTY);
		}

		private AnswerStreamState append(AiMessageResultDTO nextResult) {
			return new AnswerStreamState(nextResult, answer + StrUtil.nullToEmpty(nextResult.getMessage()));
		}

	}

}
