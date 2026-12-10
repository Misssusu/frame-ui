/*
 * Copyright (c) 2020 pig4cloud Authors. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.shiwensoft.frame.common.milvus;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.RelevanceScore;
import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.common.ConsistencyLevel;
import io.milvus.v2.service.vector.response.QueryResp;
import io.milvus.v2.service.vector.response.SearchResp;

import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

import static com.google.gson.ToNumberPolicy.LONG_OR_DOUBLE;
import static com.shiwensoft.frame.common.milvus.CollectionOperationsExecutor.queryForVectors;
import static com.shiwensoft.frame.common.milvus.Generator.generateEmptyJsons;
import static com.shiwensoft.frame.common.milvus.Generator.generateEmptyScalars;
import static dev.langchain4j.internal.Utils.isNullOrBlank;
import static dev.langchain4j.internal.Utils.isNullOrEmpty;
import static java.util.stream.Collectors.toList;

/**
 * 数据映射转换器
 * <p>
 * 负责在 LangChain4j 数据结构和 Milvus 数据结构之间进行转换，包括：
 * <ul>
 *     <li>嵌入向量的转换</li>
 *     <li>文本段落的转换</li>
 *     <li>搜索结果的转换</li>
 *     <li>元数据的转换</li>
 * </ul>
 * </p>
 *
 * @author frame
 * @since 2024/12/01
 */
class Mapper {

	/**
	 * Gson 实例，配置为将数字解析为 Long 或 Double
	 */
	private static final Gson GSON = new GsonBuilder().setObjectToNumberStrategy(LONG_OR_DOUBLE).create();

	/**
	 * Map 类型的 TypeToken，用于 JSON 反序列化
	 */
	private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {
	}.getType();

	/**
	 * 将嵌入向量列表转换为浮点数列表的列表
	 *
	 * @param embeddings 嵌入向量列表
	 * @return 浮点数列表的列表
	 */
	static List<List<Float>> toVectors(List<Embedding> embeddings) {
		return embeddings.stream().map(Embedding::vectorAsList).collect(toList());
	}

	/**
	 * 将稀疏嵌入向量列表转换为有序映射列表
	 * <p>
	 * 每个稀疏向量转换为 SortedMap，键为索引（Long），值为权重（Float）
	 * </p>
	 *
	 * @param embeddings 稀疏嵌入向量列表
	 * @return 有序映射列表
	 */
	static List<SortedMap<Long, Float>> toSparseVectors(List<SparseEmbedding> embeddings) {
		return embeddings.stream().map(e -> {
			long[] indices = e.getIndices();
			float[] values = e.getValues();

			SortedMap<Long, Float> map = new TreeMap<>();
			for (int i = 0; i < indices.length; i++) {
				map.put(indices[i], values[i]);
			}
			return map;
		}).collect(Collectors.toList());
	}

	/**
	 * 将文本段落列表转换为文本字符串列表
	 * <p>
	 * 如果 textSegments 为空，则返回指定数量的空字符串列表
	 * </p>
	 *
	 * @param textSegments 文本段落列表
	 * @param size         期望的列表大小
	 * @return 文本字符串列表
	 */
	static List<String> toScalars(List<TextSegment> textSegments, int size) {
		return isNullOrEmpty(textSegments) ? generateEmptyScalars(size) : textSegmentsToScalars(textSegments);
	}

	/**
	 * 将文本段落列表转换为元数据 JSON 对象列表
	 * <p>
	 * 如果 textSegments 为空，则返回指定数量的空 JSON 对象列表
	 * </p>
	 *
	 * @param textSegments 文本段落列表
	 * @param size         期望的列表大小
	 * @return JsonObject 列表
	 */
	static List<JsonObject> toMetadataJsons(List<TextSegment> textSegments, int size) {
		return isNullOrEmpty(textSegments) ? generateEmptyJsons(size)
				: textSegments.stream()
					.map(segment -> GSON.toJsonTree(segment.metadata().toMap()).getAsJsonObject())
					.collect(toList());
	}

	/**
	 * 从文本段落列表中提取纯文本内容
	 *
	 * @param textSegments 文本段落列表
	 * @return 文本字符串列表
	 */
	static List<String> textSegmentsToScalars(List<TextSegment> textSegments) {
		return textSegments.stream().map(TextSegment::text).collect(toList());
	}

	/**
	 * 将 Milvus 搜索结果转换为 LangChain4j 的 EmbeddingMatch 列表
	 *
	 * @param milvusClientV2         Milvus 客户端实例
	 * @param searchResp             Milvus 搜索响应
	 * @param collectionName         集合名称
	 * @param fieldDefinition        字段定义配置
	 * @param consistencyLevel       一致性级别
	 * @param queryForVectorOnSearch 是否在搜索时查询向量数据
	 * @param hybridScoreUpperBound  HYBRID 混合检索的融合分数理论上界（由实际 Ranker 推导）；
	 *                               为 null 表示非混合检索，分数按余弦相似度转换
	 * @return EmbeddingMatch 列表
	 */
	static List<EmbeddingMatch<TextSegment>> toEmbeddingMatches(MilvusClientV2 milvusClientV2, SearchResp searchResp,
			String collectionName, FieldDefinition fieldDefinition, ConsistencyLevel consistencyLevel,
			boolean queryForVectorOnSearch, Double hybridScoreUpperBound) {
		List<EmbeddingMatch<TextSegment>> matches = new ArrayList<>();

		// 如果需要，查询嵌入向量数据
		Map<String, Embedding> idToEmbedding = new HashMap<>();
		if (queryForVectorOnSearch && !searchResp.getSearchResults().isEmpty()
				&& !searchResp.getSearchResults().get(0).isEmpty()) {
			try {
				// 收集所有搜索结果的 ID
				List<String> rowIds = searchResp.getSearchResults()
					.stream()
					.flatMap(Collection::stream)
					.map(searchResult -> {
						if (searchResult.getId() != null) {
							return searchResult.getId().toString();
						}
						return searchResult.getEntity().get(fieldDefinition.getIdFieldName()).toString();
					})
					.collect(Collectors.toList());

				// 根据 ID 查询对应的嵌入向量
				idToEmbedding.putAll(
						queryEmbeddings(milvusClientV2, collectionName, fieldDefinition, rowIds, consistencyLevel));
			}
			catch (Exception e) {
				// 如果查询失败，抛出异常
				throw new RuntimeException(e);
			}
		}

		// 遍历搜索结果，构建 EmbeddingMatch 对象
		for (int i = 0; i < searchResp.getSearchResults().get(0).size(); i++) {
			double score = searchResp.getSearchResults().get(0).get(i).getScore();

			// 获取行 ID
			String rowId = searchResp.getSearchResults().get(0).get(i).getId().toString();
			if (rowId == null) {
				rowId = searchResp.getSearchResults()
					.get(0)
					.get(i)
					.getEntity()
					.get(fieldDefinition.getIdFieldName())
					.toString();
			}

			// 获取嵌入向量（如果已查询）
			Embedding embedding = idToEmbedding.get(rowId);

			// 转换为 TextSegment
			TextSegment textSegment = toTextSegment(searchResp.getSearchResults().get(0).get(i), fieldDefinition);

			// 转换为 0-1 相关性分数：HYBRID 模式是融合分，按实际 Ranker 的上界归一；其余模式按余弦相似度转换
			double relevanceScore = Objects.nonNull(hybridScoreUpperBound)
					? normalizeHybridScore(score, hybridScoreUpperBound)
					: RelevanceScore.fromCosineSimilarity(score);
			EmbeddingMatch<TextSegment> embeddingMatch = new EmbeddingMatch<>(relevanceScore, rowId, embedding,
					textSegment);
			matches.add(embeddingMatch);
		}

		return matches;
	}

	/**
	 * 归一化 HYBRID 模式的融合分数到 0-1 区间
	 * <p>
	 * 融合分（如 RRF 的 sum(1/(k+rank))，两路上界仅 2/(k+1)≈0.033）若直接按余弦相似度转换，
	 * 所有结果会被挤压在 50%~51.6%，既无区分度，也导致数据集匹配率阈值退化为全有或全无的开关。
	 * 按调用方依据实际 Ranker 推导的理论上界线性映射，排序不变；min/max 兜底防止越界。
	 * @param score      原始融合分数
	 * @param upperBound 融合分数理论上界（由实际 Ranker 推导）
	 * @return 归一化后的相关性分数（0-1）
	 */
	private static double normalizeHybridScore(double score, double upperBound) {
		if (upperBound <= 0) {
			return Math.min(1.0, Math.max(0.0, score));
		}
		return Math.min(1.0, Math.max(0.0, score / upperBound));
	}

	/**
	 * 将搜索结果转换为 TextSegment
	 *
	 * @param searchResult    单条搜索结果
	 * @param fieldDefinition 字段定义配置
	 * @return TextSegment 对象，如果文本为空则返回 null
	 */
	private static TextSegment toTextSegment(SearchResp.SearchResult searchResult, FieldDefinition fieldDefinition) {
		// 获取文本内容
		Object textField = searchResult.getEntity().get(fieldDefinition.getTextFieldName());
		String text = textField == null ? null : textField.toString();
		if (isNullOrBlank(text)) {
			return null;
		}

		// 如果没有元数据，只返回文本
		if (!searchResult.getEntity().containsKey(fieldDefinition.getMetadataFieldName())) {
			return TextSegment.from(text);
		}

		// 包含元数据，一并返回
		JsonObject metadata = (JsonObject) searchResult.getEntity().get(fieldDefinition.getMetadataFieldName());
		return TextSegment.from(text, toMetadata(metadata));
	}

	/**
	 * 将 JSON 对象转换为 LangChain4j 的 Metadata
	 *
	 * @param metadata JSON 格式的元数据
	 * @return Metadata 对象
	 */
	private static Metadata toMetadata(JsonObject metadata) {
		Map<String, Object> metadataMap = GSON.fromJson(metadata, MAP_TYPE);

		// 处理 BigDecimal 类型，转换为 double
		metadataMap.forEach((key, value) -> {
			if (value instanceof BigDecimal) {
				// 安全转换：Metadata 中允许的最大类型是 double，不会丢失信息
				metadataMap.put(key, ((BigDecimal) value).doubleValue());
			}
		});

		return Metadata.from(metadataMap);
	}

	/**
	 * 根据 ID 列表查询对应的嵌入向量
	 *
	 * @param milvusClientV2   Milvus 客户端实例
	 * @param collectionName   集合名称
	 * @param fieldDefinition  字段定义配置
	 * @param rowIds           要查询的行 ID 列表
	 * @param consistencyLevel 一致性级别
	 * @return ID 到 Embedding 的映射
	 */
	@SuppressWarnings("unchecked")
	private static Map<String, Embedding> queryEmbeddings(MilvusClientV2 milvusClientV2, String collectionName,
			FieldDefinition fieldDefinition, List<String> rowIds, ConsistencyLevel consistencyLevel) {
		QueryResp queryResults = queryForVectors(milvusClientV2, collectionName, fieldDefinition, rowIds,
				consistencyLevel);

		Map<String, Embedding> idToEmbedding = new HashMap<>();
		for (QueryResp.QueryResult result : queryResults.getQueryResults()) {
			Map<String, Object> row = result.getEntity();
			String id = row.get(fieldDefinition.getIdFieldName()).toString();
			List<Float> vector = (List<Float>) row.get(fieldDefinition.getVectorFieldName());
			idToEmbedding.put(id, Embedding.from(vector));
		}

		return idToEmbedding;
	}

}
