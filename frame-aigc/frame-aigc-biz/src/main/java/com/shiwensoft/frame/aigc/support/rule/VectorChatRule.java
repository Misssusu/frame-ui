package com.shiwensoft.frame.aigc.support.rule;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.constant.EmbedBizTypeEnums;
import com.shiwensoft.frame.aigc.constant.KnowledgeModeEnums;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.support.handler.rag.RagDocumentVisibilityResolver;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.UnifiedRagStrategy;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceContext;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceStages;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.systemone.DecisionRoutingService;
import com.shiwensoft.frame.aigc.support.provider.SimpleEmbeddingProvider;
import com.shiwensoft.frame.aigc.support.util.ChatMessageContextHolder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.Nullable;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.shiwensoft.frame.aigc.support.provider.SimpleEmbeddingProvider.TEMP_ID;
import static dev.langchain4j.store.embedding.filter.MetadataFilterBuilder.metadataKey;

/**
 * 基于向量知识库的聊天规则
 * <p>
 * 重构后使用统一RAG服务，实现检索增强生成(RAG)的聊天功能： 1. 向量检索 - 将用户问题转换为向量，在知识库中检索相关内容 2. 智能策略选择 -
 * 自动选择标准问答或向量检索策略 3. 降级处理 - 标准化数据优先，无匹配时自动降级到语义检索
 * </p>
 *
 * <p>
 * 使用场景： - 企业知识库问答 - 文档检索与总结 - FAQ自动回复 - 专业领域问答
 * </p>
 *
 * @author frame
 * @date 2024/3/26
 */
@Slf4j
@Component("vectorChat")
public class VectorChatRule implements ChatRule {

	private final AiDatasetService aiDatasetService;

	private final DecisionRoutingService decisionRoutingService;

	private final ModelProvider modelProvider;

	private final RagDocumentVisibilityResolver visibilityResolver;

	/**
	 * 标准问答策略
	 */
	private final UnifiedRagStrategy standardQuestionAnswerStrategy;

	/**
	 * 向量检索增强生成策略
	 */
	private final UnifiedRagStrategy vectorRetrievalAugmentedGenerationStrategy;

	/**
	 * 创建基于向量知识库的聊天规则。
	 * @param aiDatasetService 知识库服务
	 * @param decisionRoutingService 决策路由服务，用于未显式选库的请求
	 * @param modelProvider 模型提供器
	 * @param visibilityResolver 文档可见范围解析器
	 * @param standardQuestionAnswerStrategy 标准问答策略
	 * @param vectorRetrievalAugmentedGenerationStrategy 向量检索增强生成策略
	 */
	public VectorChatRule(AiDatasetService aiDatasetService, ModelProvider modelProvider,
			DecisionRoutingService decisionRoutingService, RagDocumentVisibilityResolver visibilityResolver,
			@Qualifier("standardQuestionAnswerStrategy") UnifiedRagStrategy standardQuestionAnswerStrategy,
			@Qualifier("vectorRetrievalAugmentedGenerationStrategy") UnifiedRagStrategy vectorRetrievalAugmentedGenerationStrategy) {
		this.aiDatasetService = aiDatasetService;
		this.decisionRoutingService = decisionRoutingService;
		this.modelProvider = modelProvider;
		this.visibilityResolver = visibilityResolver;
		this.standardQuestionAnswerStrategy = standardQuestionAnswerStrategy;
		this.vectorRetrievalAugmentedGenerationStrategy = vectorRetrievalAugmentedGenerationStrategy;
	}

	/**
	 * 处理基于知识库的聊天请求
	 * <p>
	 * 直接使用RAG策略处理，根据数据集配置选择合适的策略
	 * </p>
	 * @param chatMessageDTO 非 null 聊天消息；datasetIds 非 null 时执行联合检索，否则使用 datasetId，
	 * 两者均未指定的内部消息走自动选库
	 * @return 基于知识库检索的响应流；多库列表无效、库不存在或无权访问时返回错误流
	 */
	@Override
	public Flux<AiMessageResultDTO> process(ChatMessageDTO chatMessageDTO) {
		if (chatMessageDTO.getDatasetIds() != null) {
			return processMultipleDatasets(chatMessageDTO);
		}
		// 如果用户没有传递，则根据用户语义查询一个 符合语义的知识库
		if (Objects.isNull(chatMessageDTO.getDatasetId())) {
			Flux<AiMessageResultDTO> just = autoChoice(chatMessageDTO);
			if (Objects.nonNull(just))
				return just;
		}

		AiDatasetEntity dataset = aiDatasetService.getById(chatMessageDTO.getDatasetId());
		DocumentVisibilityScope visibilityScope = visibilityResolver.resolve(dataset.getId());
		boolean traceEnabled = isTraceEnabled(chatMessageDTO, dataset);
		if (!traceEnabled) {
			return processWithoutTrace(chatMessageDTO, dataset, visibilityScope);
		}

		RagTraceContext traceContext = RagTraceContext.create(true, chatMessageDTO.getMessageKey());
		Flux<AiMessageResultDTO> businessResult = Flux
			.defer(() -> processWithTrace(chatMessageDTO, dataset, traceContext, visibilityScope))
			.doOnComplete(traceContext::complete)
			.doOnCancel(traceContext::complete)
			.doOnError(error -> traceContext.complete());

		return Flux.mergeDelayError(2, traceContext.events(), businessResult);
	}

	// 在召回前确认全部请求知识库可访问，并固定各库的文档可见范围。
	private Flux<AiMessageResultDTO> processMultipleDatasets(ChatMessageDTO message) {
		try {
			List<AiDatasetEntity> datasets = resolveMultipleDatasets(message);
			return vectorRetrievalAugmentedGenerationStrategy.processMultiDatasetChat(datasets, message,
					resolveScopes(datasets));
		}
		catch (IllegalArgumentException exception) {
			return Flux.error(exception);
		}
	}

	/**
	 * 完成整组知识库授权和文档可见范围解析后，联合召回并返回统一排序的切片。
	 * <p>
	 * 调用时按当前认证身份查询可访问知识库，未登录时仅允许公开库；先去重并保留请求顺序， 再固定文档可见范围。任一知识库不存在或无权访问时整组拒绝，不执行部分召回。
	 * 召回在订阅时执行，各库使用自己的检索配置，首库提供最终重排和 TopK，不生成回答。
	 * @param message 非 null 的查询消息，content 为待检索问题；datasetIds 必须为非空正整数列表， 不能用旧 datasetId
	 * 替代；订阅完成前不得修改消息
	 * @return 非 null 的响应流，成功时发出一份切片列表，无命中时发出空列表；非法 ID、空列表、 不存在或无权访问的知识库以
	 * IllegalArgumentException 错误信号报告；异步检索错误原样传播
	 * @throws NullPointerException message 为 null 时抛出
	 * @throws RuntimeException 查询知识库或解析文档范围出现未转换为错误信号的同步异常时抛出
	 */
	public Mono<List<AiSliceReCallDTO>> recallMultipleDatasets(ChatMessageDTO message) {
		try {
			List<AiDatasetEntity> datasets = resolveMultipleDatasets(message);
			return vectorRetrievalAugmentedGenerationStrategy.recallMultipleDatasets(datasets, message,
					resolveScopes(datasets));
		}
		catch (IllegalArgumentException exception) {
			return Mono.error(exception);
		}
	}

	private List<AiDatasetEntity> resolveMultipleDatasets(ChatMessageDTO message) {
		List<Long> ids = message.getDatasetIds();
		if (CollUtil.isEmpty(ids) || ids.stream().anyMatch(id -> id == null || id <= 0)) {
			throw new IllegalArgumentException("datasetIds 必须为非空正整数列表");
		}
		ids = ids.stream().distinct().toList();
		var user = SecurityUtils.getUser();
		List<AiDatasetEntity> accessible = user == null ? aiDatasetService.listByIds(ids)
			.stream()
			.filter(dataset -> YesNoEnum.YES.getCode().equals(dataset.getPublicFlag()))
			.toList() : aiDatasetService.listAccessibleDatasets(user.getId());
		Map<Long, AiDatasetEntity> byId = new LinkedHashMap<>();
		accessible.forEach(dataset -> byId.put(dataset.getId(), dataset));
		if (!byId.keySet().containsAll(ids)) {
			throw new IllegalArgumentException("联合检索中存在不存在或无权访问的知识库");
		}
		return ids.stream().map(byId::get).toList();
	}

	private Map<Long, DocumentVisibilityScope> resolveScopes(List<AiDatasetEntity> datasets) {
		Map<Long, DocumentVisibilityScope> scopes = new LinkedHashMap<>();
		datasets.forEach(dataset -> scopes.put(dataset.getId(), visibilityResolver.resolve(dataset.getId())));
		return scopes;
	}

	private Flux<AiMessageResultDTO> processWithoutTrace(ChatMessageDTO chatMessageDTO, AiDatasetEntity dataset,
			DocumentVisibilityScope visibilityScope) {
		DimensionAwareEmbeddingModel embeddingModel = modelProvider.getEmbeddingModel(dataset.getEmbeddingModel());
		Embedding queryEmbedding = embeddingModel.embed(chatMessageDTO.getContent()).content();

		if (shouldUseStandardQuestion(dataset)) {
			Flux<AiMessageResultDTO> standardResult = standardQuestionAnswerStrategy
				.processChat(queryEmbedding, dataset, chatMessageDTO, visibilityScope)
				.cache();
			return standardResult.switchIfEmpty(Flux.defer(() -> vectorRetrievalAugmentedGenerationStrategy
				.processChat(queryEmbedding, dataset, chatMessageDTO, visibilityScope)));
		}

		return vectorRetrievalAugmentedGenerationStrategy.processChat(queryEmbedding, dataset, chatMessageDTO,
				visibilityScope);
	}

	private Flux<AiMessageResultDTO> processWithTrace(ChatMessageDTO chatMessageDTO, AiDatasetEntity dataset,
			RagTraceContext traceContext, DocumentVisibilityScope visibilityScope) {
		traceContext.started(RagTraceStages.CONFIG);
		traceContext.completed(RagTraceStages.CONFIG, effectiveConfig(dataset));

		Map<String, Object> embeddingInput = new LinkedHashMap<>();
		embeddingInput.put("model", dataset.getEmbeddingModel());
		embeddingInput.put("inputLength", chatMessageDTO.getContent().length());
		traceContext.started(RagTraceStages.QUERY_EMBEDDING, embeddingInput);
		Embedding queryEmbedding;
		try {
			DimensionAwareEmbeddingModel embeddingModel = modelProvider.getEmbeddingModel(dataset.getEmbeddingModel());
			queryEmbedding = embeddingModel.embed(chatMessageDTO.getContent()).content();
			Map<String, Object> embeddingResult = new LinkedHashMap<>();
			embeddingResult.put("model", dataset.getEmbeddingModel());
			embeddingResult.put("dimensions", queryEmbedding.vector().length);
			traceContext.completed(RagTraceStages.QUERY_EMBEDDING, embeddingResult);
		}
		catch (Exception exception) {
			traceContext.failed(RagTraceStages.QUERY_EMBEDDING, "EMBEDDING_FAILED", "问题向量化失败");
			throw exception;
		}

		if (!shouldUseStandardQuestion(dataset)) {
			return vectorRetrievalAugmentedGenerationStrategy.processChat(queryEmbedding, dataset, chatMessageDTO,
					traceContext, visibilityScope);
		}

		AtomicBoolean standardAnswered = new AtomicBoolean(false);
		Flux<AiMessageResultDTO> standardResult = standardQuestionAnswerStrategy
			.processChat(queryEmbedding, dataset, chatMessageDTO, traceContext, visibilityScope)
			.doOnNext(result -> {
				if (Objects.isNull(result.getTraceEvent())) {
					standardAnswered.set(true);
				}
			});

		return standardResult.concatWith(Flux.defer(() -> {
			if (standardAnswered.get()) {
				return Flux.empty();
			}
			return vectorRetrievalAugmentedGenerationStrategy.processChat(queryEmbedding, dataset, chatMessageDTO,
					traceContext, visibilityScope);
		}));
	}

	private static boolean isTraceEnabled(ChatMessageDTO chatMessageDTO, AiDatasetEntity dataset) {
		boolean requested = Objects.nonNull(chatMessageDTO.getExtDetails())
				&& Boolean.TRUE.equals(chatMessageDTO.getExtDetails().getRagTraceRequested());
		return requested && YesNoEnum.YES.getCode().equals(dataset.getRagTraceFlag());
	}

	private static boolean shouldUseStandardQuestion(AiDatasetEntity dataset) {
		return YesNoEnum.YES.getCode().equals(dataset.getStandardFlag())
				|| KnowledgeModeEnums.SERVICE.getMode().equals(dataset.getKnowledgeMode());
	}

	private static Map<String, Object> effectiveConfig(AiDatasetEntity dataset) {
		Map<String, Object> config = new LinkedHashMap<>();
		config.put("datasetId", dataset.getId());
		config.put("topK", dataset.getTopK());
		config.put("minScore", Objects.nonNull(dataset.getScore()) ? dataset.getScore() / 100D : null);
		config.put("embeddingModel", dataset.getEmbeddingModel());
		config.put("rerankerEnabled", StrUtil.isNotBlank(dataset.getRerankerModel()));
		config.put("rerankerModel", dataset.getRerankerModel());
		config.put("standardAnswerEnabled", shouldUseStandardQuestion(dataset));
		config.put("synonymExpansionEnabled", ArrayUtil.isNotEmpty(dataset.getTerminologyIds()));
		config.put("webSearchFallbackEnabled", YesNoEnum.YES.getCode().equals(dataset.getWebSearchFlag()));
		return config;
	}

	@Nullable
	private Flux<AiMessageResultDTO> autoChoice(ChatMessageDTO chatMessageDTO) {
		DecisionRoutingService.Selection<AiDatasetEntity> selection = decisionRoutingService
			.selectDataset(chatMessageDTO);
		if (!selection.useLegacy()) {
			if (selection.status() != DecisionRoutingService.Status.MATCH) {
				return Flux.just(new AiMessageResultDTO(selection.message("知识库")));
			}
			chatMessageDTO.setDatasetId(selection.items().get(0).getId());
			ChatMessageContextHolder.set(chatMessageDTO);
			return null;
		}
		EmbeddingSearchResult<TextSegment> searchResult = SimpleEmbeddingProvider.search(chatMessageDTO.getContent(),
				metadataKey(EmbedBizTypeEnums.Fields.type).isEqualTo(EmbedBizTypeEnums.DATASET.getType()));

		if (Objects.isNull(searchResult) || searchResult.matches().isEmpty()) {
			return Flux.just(new AiMessageResultDTO("未找到相关知识库，请点击下方+按钮选择目标知识库"));
		}

		Long dataId = searchResult.matches().get(0).embedded().metadata().getLong(TEMP_ID);
		// 修改上下文中目标功能名称
		chatMessageDTO.setDatasetId(dataId);
		ChatMessageContextHolder.set(chatMessageDTO);
		return null;
	}

}
