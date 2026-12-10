package com.shiwensoft.frame.aigc.support.handler.rag.strategy.impl;

import java.util.Objects;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.NumberUtil;
import com.shiwensoft.frame.aigc.constant.DocumentTypeEnums;
import com.shiwensoft.frame.aigc.constant.KnowledgeModeEnums;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallDTO;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallRequestDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import com.shiwensoft.frame.aigc.support.handler.rag.RagDocumentVisibilityResolver;
import com.shiwensoft.frame.aigc.support.handler.rag.SynonymQueryExpander;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.RagHelper;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.UnifiedRagStrategy;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 标准检索策略实现
 * <p>
 * 适用于大多数向量数据库的标准检索逻辑 支持向量检索、全文检索和重排序功能
 * </p>
 *
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StandardRetrievalStrategy implements UnifiedRagStrategy {

	private final ModelProvider modelProvider;

	private final SynonymQueryExpander synonymQueryExpander;

	private final AiDocumentMapper aiDocumentMapper;

	private final RagDocumentVisibilityResolver visibilityResolver;

	@Override
	public boolean supports(String handlerType) {
		// 标准检索策略支持所有处理类型
		return true;
	}

	/**
	 * 执行知识检索操作
	 * @param requestDTO 检索请求参数
	 * @param dataset 数据集实体
	 * @param embeddingStore 向量存储
	 * @return 检索结果列表
	 */
	@Override
	public List<AiSliceReCallDTO> performRetrieval(AiSliceReCallRequestDTO requestDTO, AiDatasetEntity dataset,
			EmbeddingStore<TextSegment> embeddingStore) {

		log.debug("使用标准检索策略进行知识召回: {}", requestDTO.getContent());

		List<Long> roleIds = requestDTO.getRoleIds();
		DocumentVisibilityScope visibilityScope = Objects.nonNull(requestDTO.getVisibilitySubject())
				? visibilityResolver.resolveForSubject(dataset.getId(), requestDTO.getVisibilitySubject())
				: Objects.isNull(roleIds) ? visibilityResolver.resolve(dataset.getId())
						: visibilityResolver.resolve(dataset.getId(), roleIds);
		if (visibilityScope.mode() == DocumentVisibilityScope.Mode.DENY_ALL) {
			return List.of();
		}

		// 1. 向量化查询内容
		DimensionAwareEmbeddingModel embeddingModel = modelProvider.getEmbeddingModel(dataset.getEmbeddingModel());
		Embedding queryEmbedding = embeddingModel.embed(requestDTO.getContent()).content();

		// 2. 执行向量相似度搜索 (如果是milvus 会自动执行全文检索)
		String documentType = KnowledgeModeEnums.isServiceMode(dataset.getKnowledgeMode())
				? DocumentTypeEnums.QUESTION.getType() : DocumentTypeEnums.ANSWER.getType();
		List<EmbeddingMatch<TextSegment>> vectorMatches = performVectorSearch(queryEmbedding, requestDTO, dataset,
				embeddingStore, visibilityScope, documentType);

		// 2.1 同义变体补召回：召回测试与聊天链路保持一致，便于运营验证词典效果
		List<SynonymQueryExpander.ExpandedQuery> expandedQueries = synonymQueryExpander.expand(requestDTO.getContent(),
				dataset.getTerminologyIds());
		vectorMatches = RagHelper.mergeSynonymRecall(vectorMatches, expandedQueries, embeddingModel, dataset, documentType,
				requestDTO.getTopK(), embeddingStore, visibilityScope);

		// 3. 合并检索结果
		List<EmbeddingMatch<TextSegment>> mergedMatches = RagHelper.mergeSearchResults(vectorMatches);

		// 4. 执行重排序（如果启用）
		List<EmbeddingMatch<TextSegment>> finalMatches = new ArrayList<>(mergedMatches);

		if (BooleanUtil.toBoolean(requestDTO.getReRanking())) {
			finalMatches = RagHelper.performReranking(mergedMatches, requestDTO.getContent());
		}

		// 5. 批量查询文档名称，避免召回结果逐条查询
		List<Long> documentIds = finalMatches.stream()
			.map(embeddingMatch -> embeddingMatch.embedded().metadata().getLong(AiSliceEntity.Fields.documentId))
			.filter(documentId -> documentId != null)
			.distinct()
			.toList();
		Map<Long, AiDocumentEntity> documentMap = CollUtil.isEmpty(documentIds) ? Map.of()
				: aiDocumentMapper.selectBatchIds(documentIds)
					.stream()
					.collect(Collectors.toMap(AiDocumentEntity::getId, Function.identity()));

		// 6. 转换为DTO格式返回
		List<AiSliceReCallDTO> results = finalMatches.stream().map(embeddingMatch -> {
			AiSliceReCallDTO dto = new AiSliceReCallDTO();
			Metadata metadata = embeddingMatch.embedded().metadata();
			Long documentId = metadata.getLong(AiSliceEntity.Fields.documentId);
			AiDocumentEntity document = documentId == null ? null : documentMap.get(documentId);

			dto.setSliceId(metadata.getLong(AiSliceEntity.Fields.sliceId));
			dto.setDocumentId(documentId);
			dto.setDocumentName(document == null ? null : document.getName());
			dto.setContent(embeddingMatch.embedded().text());
			dto.setScore(NumberUtil.formatPercent(embeddingMatch.score(), 4));
			dto.setMetadata(metadata.toString());

			return dto;
		}).toList();

		log.debug("标准检索策略: 返回 {} 个结果", results.size());
		return results;
	}

	/**
	 * 执行向量相似度搜索
	 */
	private List<EmbeddingMatch<TextSegment>> performVectorSearch(Embedding queryEmbedding,
			AiSliceReCallRequestDTO requestDTO, AiDatasetEntity dataset, EmbeddingStore<TextSegment> embeddingStore,
			DocumentVisibilityScope visibilityScope, String documentType) {
		// 构建搜索请求
		EmbeddingSearchRequest searchRequest = RagHelper.buildSearchRequest(requestDTO.getContent(), queryEmbedding,
				dataset, documentType, requestDTO.getTopK(), null, embeddingStore, visibilityScope);

		// 执行搜索
		EmbeddingSearchResult<TextSegment> searchResult = embeddingStore.search(searchRequest);

		return searchResult.matches();
	}

}
