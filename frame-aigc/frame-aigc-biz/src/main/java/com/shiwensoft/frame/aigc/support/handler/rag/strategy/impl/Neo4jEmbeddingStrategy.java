package com.shiwensoft.frame.aigc.support.handler.rag.strategy.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import com.shiwensoft.frame.aigc.config.AsyncEmbeddingConfiguration;
import com.shiwensoft.frame.aigc.constant.DocumentTypeEnums;
import com.shiwensoft.frame.aigc.constant.KnowledgeModeEnums;
import com.shiwensoft.frame.aigc.constant.SliceStatusEnums;
import com.shiwensoft.frame.aigc.constant.SourceTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.mapper.AiSliceMapper;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.EmbeddingStrategy;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.neo4j.embedding.Neo4jEmbeddingStore;
import com.shiwensoft.frame.common.neo4j.graph.Neo4jGraphEmbeddingStoreIngestor;
import com.shiwensoft.frame.common.neo4j.graph.Neo4jSummaryGraphIngestor;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.document.splitter.DocumentByParagraphSplitter;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.aigc.support.handler.rag.Neo4jEmbeddingStoreFactory.DRIVER_MAP;

/**
 * Neo4j 向量化策略实现
 * <p>
 * 专门处理 Neo4j 图数据库的向量化逻辑，支持文档摘要和层次化存储 使用 Neo4j 的图嵌入处理器来完成批量向量化操作
 * </p>
 *
 * @author pig
 * @date 2024-03-14
 */
@Slf4j
@Component
public class Neo4jEmbeddingStrategy implements EmbeddingStrategy {

	private final ModelProvider modelProvider;

	private final AiSliceMapper sliceMapper;

	private final EmbeddingStoreService embeddingStoreService;

	private final AsyncEmbeddingConfiguration asyncConfig;

	private final Executor embeddingExecutor;

	public Neo4jEmbeddingStrategy(ModelProvider modelProvider, AiSliceMapper sliceMapper,
			EmbeddingStoreService embeddingStoreService, AsyncEmbeddingConfiguration asyncConfig,
			@Qualifier("embeddingExecutor") Executor embeddingExecutor) {
		this.modelProvider = modelProvider;
		this.sliceMapper = sliceMapper;
		this.embeddingStoreService = embeddingStoreService;
		this.asyncConfig = asyncConfig;
		this.embeddingExecutor = embeddingExecutor;
	}

	@Override
	public boolean supports(EmbeddingStore<TextSegment> embeddingStore) {
		return embeddingStore instanceof Neo4jEmbeddingStore;
	}

	@Override
	public void processEmbedding(AiDocumentEntity documentEntity, AiDatasetEntity aiDataset,
			List<AiSliceEntity> sliceEntityList, EmbeddingStore<TextSegment> embeddingStore) {

		log.info("使用 Neo4j 策略处理文档向量化: {}, 切片数量: {}", documentEntity.getName(), sliceEntityList.size());

		long startTime = System.currentTimeMillis();

		// 检查内容是否为空
		String combinedContent = sliceEntityList.stream().map(AiSliceEntity::getContent).collect(Collectors.joining());
		if (StrUtil.isBlank(combinedContent)) {
			log.warn("Neo4j 策略: 文档内容为空，跳过处理: {}", documentEntity.getId());
			return;
		}

		try {
			// 阶段1: 生成个体切片向量（用于 RAG 检索）
			processIndividualSliceEmbedding(documentEntity, aiDataset, sliceEntityList, embeddingStore);

			// 阶段2: 生成 Neo4j 图嵌入（用于知识图谱）
			processGraphEmbedding(documentEntity, aiDataset, sliceEntityList, embeddingStore, combinedContent);

			long duration = System.currentTimeMillis() - startTime;
			log.info("Neo4j 策略: 成功处理 {} 个切片，耗时 {} ms", sliceEntityList.size(), duration);
		}
		catch (Exception e) {
			log.error("Neo4j 策略: 处理文档向量化失败: {}", documentEntity.getName(), e);
			// 标记所有切片为失败状态
			sliceEntityList.forEach(slice -> {
				slice.setSliceStatus(SliceStatusEnums.FAILED.getStatus());
				sliceMapper.updateById(slice);
			});
			throw e;
		}
	}

	/**
	 * 阶段1: 处理个体切片向量化（用于 RAG 检索）
	 * <p>
	 * 为每个切片单独生成向量，存储到 Neo4j 向量库中
	 * 注意：Neo4j 个体切片使用简单的向量存储，不建立父子关系
	 */
	private void processIndividualSliceEmbedding(AiDocumentEntity documentEntity, AiDatasetEntity aiDataset,
			List<AiSliceEntity> sliceEntityList, EmbeddingStore<TextSegment> embeddingStore) {

		log.info("Neo4j 阶段1: 开始生成个体切片向量, 切片数: {}", sliceEntityList.size());

		// 获取向量化模型
		DimensionAwareEmbeddingModel embeddingModel = modelProvider.getEmbeddingModel(aiDataset.getEmbeddingModel());

		// Neo4j 需要特殊处理：临时使用简单的实体创建查询（不需要 parentId）
		String originalQuery = null;
		if (embeddingStore instanceof Neo4jEmbeddingStore neo4jStore) {
			originalQuery = saveAndSetSimpleEntityQuery(neo4jStore);
		}

		try {
			// 检查是否启用异步处理
			if (asyncConfig.isEnabled() && sliceEntityList.size() > 1) {
				processSliceEmbeddingAsync(documentEntity, aiDataset, sliceEntityList, embeddingModel, embeddingStore);
			}
			else {
				processSliceEmbeddingSync(documentEntity, aiDataset, sliceEntityList, embeddingModel, embeddingStore);
			}
		}
		finally {
			// 恢复原始查询（用于阶段2的图嵌入）
			if (embeddingStore instanceof Neo4jEmbeddingStore neo4jStore && originalQuery != null) {
				neo4jStore.setEntityCreationQuery(originalQuery);
			}
		}

		log.info("Neo4j 阶段1: 个体切片向量生成完成");
	}

	/**
	 * 保存原始查询并设置简单的实体创建查询（不需要 parentId）
	 */
	private String saveAndSetSimpleEntityQuery(Neo4jEmbeddingStore neo4jStore) {
		// 使用反射获取原始查询
		String originalQuery = null;
		try {
			java.lang.reflect.Field field = Neo4jEmbeddingStore.class.getDeclaredField("entityCreationQuery");
			field.setAccessible(true);
			originalQuery = (String) field.get(neo4jStore);
		}
		catch (Exception e) {
			log.warn("无法获取原始 entityCreationQuery: {}", e.getMessage());
		}

		// 设置简单的实体创建查询（默认的 ENTITIES_CREATION，不需要 parentId）
		neo4jStore.setEntityCreationQuery(Neo4jEmbeddingStore.ENTITIES_CREATION);
		return originalQuery;
	}

	/**
	 * 同步处理切片向量化
	 */
	private void processSliceEmbeddingSync(AiDocumentEntity documentEntity, AiDatasetEntity aiDataset,
			List<AiSliceEntity> sliceEntityList, DimensionAwareEmbeddingModel embeddingModel,
			EmbeddingStore<TextSegment> embeddingStore) {

		int processedCount = 0;
		int failedCount = 0;

		for (AiSliceEntity slice : sliceEntityList) {
			try {
				if (processSlice(slice, documentEntity, aiDataset, embeddingModel, embeddingStore)) {
					processedCount++;
				}
				else {
					failedCount++;
				}
			}
			catch (Exception e) {
				log.warn("切片 {} 向量化失败: {}", slice.getName(), e.getMessage(), e);
				slice.setSliceStatus(SliceStatusEnums.FAILED.getStatus());
				failedCount++;
			}

			sliceMapper.updateById(slice);
		}

		log.info("同步模式: 成功处理 {} 个切片，失败 {} 个", processedCount, failedCount);
	}

	/**
	 * 异步并发处理切片向量化
	 */
	private void processSliceEmbeddingAsync(AiDocumentEntity documentEntity, AiDatasetEntity aiDataset,
			List<AiSliceEntity> sliceEntityList, DimensionAwareEmbeddingModel embeddingModel,
			EmbeddingStore<TextSegment> embeddingStore) {

		log.debug("使用异步模式处理切片向量化: {}, 批次大小: {}", documentEntity.getName(), asyncConfig.getBatchSize());

		AtomicInteger processedCount = new AtomicInteger(0);
		AtomicInteger failedCount = new AtomicInteger(0);

		List<AiSliceEntity> processedSlices = java.util.Collections.synchronizedList(new ArrayList<>());

		List<List<AiSliceEntity>> batches = partitionList(sliceEntityList, asyncConfig.getBatchSize());
		List<CompletableFuture<Void>> futures = new ArrayList<>();

		// 获取当前租户ID，用于异步任务中保持租户上下文
		Long tenantId = TenantContextHolder.getTenantId();

		for (List<AiSliceEntity> batch : batches) {
			for (AiSliceEntity slice : batch) {
				CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
					TenantBroker.runAs(tenantId, t -> {
						try {
							if (processSlice(slice, documentEntity, aiDataset, embeddingModel, embeddingStore)) {
								processedCount.incrementAndGet();
							}
							else {
								failedCount.incrementAndGet();
							}
						}
						catch (Exception e) {
							log.warn("切片 {} 向量化失败: {}", slice.getName(), e.getMessage(), e);
							slice.setSliceStatus(SliceStatusEnums.FAILED.getStatus());
							failedCount.incrementAndGet();
						}
						processedSlices.add(slice);
					});
				}, embeddingExecutor);

				futures.add(future);
			}

			try {
				CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
						.get(asyncConfig.getTaskTimeout(), TimeUnit.SECONDS);
				futures.clear();
			}
			catch (Exception e) {
				log.error("批次处理超时或失败: {}", e.getMessage(), e);
			}
		}

		// 批量更新切片状态
		batchUpdateSlices(processedSlices);

		log.info("异步模式: 成功处理 {} 个切片，失败 {} 个", processedCount.get(), failedCount.get());
	}

	/**
	 * 处理单个切片的向量化
	 */
	private boolean processSlice(AiSliceEntity slice, AiDocumentEntity documentEntity, AiDatasetEntity aiDataset,
			DimensionAwareEmbeddingModel embeddingModel, EmbeddingStore<TextSegment> embeddingStore) {

		if (StrUtil.isBlank(slice.getContent())) {
			log.warn("切片内容为空，跳过向量化: sliceId={}", slice.getSliceId());
			slice.setSliceStatus(SliceStatusEnums.FAILED.getStatus());
			return false;
		}

		// 如果切片已经向量化，先删除旧的向量数据
		if (StrUtil.isNotBlank(slice.getQdrantId())) {
			removeExistingEmbedding(aiDataset, slice);
		}

		// 构建向量化内容
		String embeddingContent = buildEmbeddingContent(slice, documentEntity, aiDataset);

		// 执行向量化
		String vectorId = performSliceEmbedding(embeddingContent, slice, documentEntity, aiDataset, embeddingModel,
				embeddingStore);

		if (StrUtil.isNotBlank(vectorId)) {
			slice.setSliceStatus(SliceStatusEnums.SLICED.getStatus());
			slice.setQdrantId(vectorId);
			log.debug("切片向量化成功: sliceId={}, vectorId={}", slice.getSliceId(), vectorId);
			return true;
		}
		else {
			slice.setSliceStatus(SliceStatusEnums.FAILED.getStatus());
			log.warn("切片向量化失败: sliceId={}", slice.getSliceId());
			return false;
		}
	}

	/**
	 * 构建向量化内容
	 */
	private String buildEmbeddingContent(AiSliceEntity slice, AiDocumentEntity documentEntity,
			AiDatasetEntity aiDataset) {

		String knowledgeMode = aiDataset.getKnowledgeMode();
		boolean isQ2QMode = KnowledgeModeEnums.isServiceMode(knowledgeMode);
		boolean isQASource = isQASourceType(documentEntity.getSourceType());

		// Q2Q 模式的 Q&A 文档：直接返回切片内容
		if (isQ2QMode && isQASource) {
			return slice.getContent();
		}

		// 其他情况：文档名称 + 切片内容
		String content = String.format("%s\n%s", documentEntity.getName(), slice.getContent());

		// 如果配置了预摘要且条件满足，追加摘要信息
		if (shouldIncludeSummary(aiDataset, documentEntity)) {
			String summary = StrUtil.subSufByLength(documentEntity.getSummary(), 200);
			content = content + summary;
		}

		return content;
	}

	/**
	 * 执行切片向量化并存储
	 */
	private String performSliceEmbedding(String content, AiSliceEntity slice, AiDocumentEntity documentEntity,
			AiDatasetEntity aiDataset, DimensionAwareEmbeddingModel embeddingModel,
			EmbeddingStore<TextSegment> embeddingStore) {

		String knowledgeMode = aiDataset.getKnowledgeMode();
		boolean isQ2QMode = KnowledgeModeEnums.isServiceMode(knowledgeMode);
		boolean isQASource = isQASourceType(documentEntity.getSourceType());

		// 执行向量化
		Response<Embedding> embeddingResponse = embeddingModel.embed(content);

		// 构建元数据
		Map<String, Object> metadataMap = new HashMap<>();
		String docType = (isQ2QMode && isQASource) ? DocumentTypeEnums.QUESTION.getType()
				: DocumentTypeEnums.ANSWER.getType();

		metadataMap.put(DocumentTypeEnums.Fields.type, docType);
		metadataMap.put(AiSliceEntity.Fields.sliceId, slice.getSliceId().toString());
		metadataMap.put(AiDocumentEntity.Fields.datasetId, documentEntity.getDatasetId().toString());
		metadataMap.put(AiSliceEntity.Fields.documentId, documentEntity.getId().toString());
		metadataMap.put(AiDocumentEntity.Fields.sourceType, documentEntity.getSourceType());

		// 客服模式 + Q&A 来源: 将答案存入元数据
		if (isQ2QMode && isQASource) {
			String answer = slice.getAnswerText();
			if (StrUtil.isNotBlank(answer)) {
				metadataMap.put(AiSliceEntity.Fields.answerText, answer);
			}
			if (slice.getImages() != null && slice.getImages().length > 0) {
				metadataMap.put(AiSliceEntity.Fields.images, String.join(",", slice.getImages()));
			}
			if (slice.getGroupId() != null) {
				metadataMap.put(AiSliceEntity.Fields.groupId, slice.getGroupId().toString());
			}
		}

		TextSegment textSegment = TextSegment.textSegment(content, new Metadata(metadataMap));
		return embeddingStore.add(embeddingResponse.content(), textSegment);
	}

	/**
	 * 判断是否为 Q&A 来源类型
	 */
	private boolean isQASourceType(String sourceType) {
		return SourceTypeEnums.QA.getType().equals(sourceType)
				|| SourceTypeEnums.MANUAL_QA.getType().equals(sourceType);
	}

	/**
	 * 删除已存在的向量数据
	 */
	private void removeExistingEmbedding(AiDatasetEntity aiDataset, AiSliceEntity slice) {
		try {
			log.debug("删除已存在的向量数据: {}", slice.getSliceId());
			embeddingStoreService.delete(aiDataset.getCollectionName(), List.of(slice.getQdrantId()));
		}
		catch (Exception e) {
			log.warn("删除旧向量数据失败: {}", e.getMessage(), e);
		}
	}

	/**
	 * 批量更新切片状态
	 */
	private void batchUpdateSlices(List<AiSliceEntity> slices) {
		if (slices.isEmpty()) {
			return;
		}

		int batchSize = 100;
		List<List<AiSliceEntity>> updateBatches = partitionList(new ArrayList<>(slices), batchSize);

		for (List<AiSliceEntity> batch : updateBatches) {
			try {
				for (AiSliceEntity slice : batch) {
					sliceMapper.updateById(slice);
				}
			}
			catch (Exception e) {
				log.error("批量更新切片状态失败: {}", e.getMessage(), e);
			}
		}
	}

	/**
	 * 将列表分批
	 */
	private <T> List<List<T>> partitionList(List<T> list, int batchSize) {
		List<List<T>> batches = new ArrayList<>();
		int size = list.size();
		for (int i = 0; i < size; i += batchSize) {
			batches.add(list.subList(i, Math.min(i + batchSize, size)));
		}
		return batches;
	}

	/**
	 * 阶段2: 处理 Neo4j 图嵌入（用于知识图谱）
	 */
	private void processGraphEmbedding(AiDocumentEntity documentEntity, AiDatasetEntity aiDataset,
			List<AiSliceEntity> sliceEntityList, EmbeddingStore<TextSegment> embeddingStore, String combinedContent) {

		log.info("Neo4j 阶段2: 开始生成图嵌入");

		// 构建文档内容，可能包含摘要
		String documentContent = buildDocumentContentForGraph(documentEntity, aiDataset, combinedContent);

		// 创建文档对象
		Document document = createDocument(documentEntity, documentContent);

		// 执行 Neo4j 图嵌入处理
		performNeo4jGraphEmbedding(aiDataset, embeddingStore, document);

		// 标记文档图状态
		documentEntity.setGraphStatus(YesNoEnum.YES.getCode());
		SpringUtil.getBean(AiDocumentMapper.class).updateById(documentEntity);

		log.info("Neo4j 阶段2: 图嵌入生成完成");
	}

	/**
	 * 构建文档内容，根据配置决定是否包含摘要
	 */
	private String buildDocumentContentForGraph(AiDocumentEntity documentEntity, AiDatasetEntity aiDataset,
			String combinedContent) {
		String documentContent = combinedContent;

		// 如果配置了预摘要且文档有摘要内容，则追加摘要信息
		if (shouldIncludeSummary(aiDataset, documentEntity)) {
			String summary = StrUtil.subSufByLength(documentEntity.getSummary(), 200);
			documentContent = summary + combinedContent;
		}

		return documentContent;
	}

	/**
	 * 判断是否应该包含摘要
	 */
	private boolean shouldIncludeSummary(AiDatasetEntity aiDataset, AiDocumentEntity documentEntity) {
		return YesNoEnum.YES.getCode().equals(aiDataset.getPreSummary())
				&& !SourceTypeEnums.QA.getType().equals(documentEntity.getSourceType())
				&& StrUtil.isNotBlank(documentEntity.getSummary());
	}

	/**
	 * 创建 Document 对象
	 */
	private Document createDocument(AiDocumentEntity documentEntity, String content) {
		Map<String, Object> metadata = Map.of("title", documentEntity.getName(), AiSliceEntity.Fields.documentId,
				documentEntity.getId().toString(), AiDocumentEntity.Fields.datasetId,
				documentEntity.getDatasetId().toString(), DocumentTypeEnums.Fields.type,
				DocumentTypeEnums.ANSWER.getType());

		return Document.from(content, Metadata.from(metadata));
	}

	/**
	 * 执行 Neo4j 图嵌入处理
	 */
	private void performNeo4jGraphEmbedding(AiDatasetEntity aiDataset, EmbeddingStore<TextSegment> embeddingStore,
			Document document) {
		// 创建文档分割器
		DocumentSplitter paragraphSplitter = new DocumentByParagraphSplitter(aiDataset.getFragmentSize(), 50);

		// 获取模型
		DimensionAwareEmbeddingModel embeddingModel = modelProvider.getEmbeddingModel(aiDataset.getEmbeddingModel());
		ChatModel chatModel = modelProvider.getAiAssistant(aiDataset.getSummaryModel()).getKey();

		// 创建 Neo4j 图嵌入处理器
		Neo4jGraphEmbeddingStoreIngestor ingestor = Neo4jSummaryGraphIngestor.builder()
			.driver(DRIVER_MAP.get(aiDataset.getCollectionName()))
			.embeddingStore(embeddingStore)
			.embeddingModel(embeddingModel)
			.questionModel(chatModel)
			.documentSplitter(paragraphSplitter)
			.build();

		// 执行图嵌入处理（不需要返回值，切片状态已在阶段1更新）
		ingestor.ingest(document);
	}

}