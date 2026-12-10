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

import com.google.gson.JsonObject;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.store.embedding.filter.Filter;
import io.milvus.v2.common.ConsistencyLevel;
import io.milvus.v2.common.IndexParam;
import io.milvus.v2.service.collection.request.DropCollectionReq;
import io.milvus.v2.service.collection.request.HasCollectionReq;
import io.milvus.v2.service.collection.request.LoadCollectionReq;
import io.milvus.v2.service.utility.request.FlushReq;
import io.milvus.v2.service.vector.request.*;
import io.milvus.v2.service.vector.request.data.EmbeddedText;
import io.milvus.v2.service.vector.request.data.FloatVec;
import io.milvus.v2.service.vector.request.data.SparseFloatVec;
import io.milvus.v2.service.collection.request.CreateCollectionReq.Function;

import java.util.*;

import static java.lang.String.format;
import static java.util.Collections.singletonList;
import static java.util.stream.Collectors.joining;

/**
 * Milvus 集合请求构建器
 * <p>
 * 负责构建各种 Milvus API 请求对象，包括：
 * <ul>
 * <li>集合管理请求（刷新、检查、删除、加载）</li>
 * <li>数据操作请求（插入、删除、查询）</li>
 * <li>搜索请求（稠密搜索、稀疏搜索、混合搜索）</li>
 * </ul>
 * </p>
 *
 * @author frame
 * @since 2024/12/01
 */
class CollectionRequestBuilder {

	/**
	 * 构建刷新集合请求
	 * @param collectionName 集合名称
	 * @return 刷新请求对象
	 */
	static FlushReq buildFlushRequest(String collectionName) {
		return FlushReq.builder().collectionNames(singletonList(collectionName)).build();
	}

	/**
	 * 构建检查集合存在请求
	 * @param collectionName 集合名称
	 * @return 检查请求对象
	 */
	static HasCollectionReq buildHasCollectionRequest(String collectionName) {
		return HasCollectionReq.builder().collectionName(collectionName).build();
	}

	/**
	 * 构建删除集合请求
	 * @param collectionName 集合名称
	 * @return 删除请求对象
	 */
	static DropCollectionReq buildDropCollectionRequest(String collectionName) {
		return DropCollectionReq.builder().collectionName(collectionName).build();
	}

	/**
	 * 构建数据插入请求
	 * @param collectionName 集合名称
	 * @param rows 要插入的数据行
	 * @return 插入请求对象
	 */
	static InsertReq buildInsertRequest(String collectionName, List<JsonObject> rows) {
		return InsertReq.builder().collectionName(collectionName).data(rows).build();
	}

	/**
	 * 构建加载集合到内存请求
	 * @param collectionName 集合名称
	 * @return 加载请求对象
	 */
	static LoadCollectionReq buildLoadCollectionInMemoryRequest(String collectionName) {
		return LoadCollectionReq.builder().collectionName(collectionName).build();
	}

	/**
	 * 构建搜索请求
	 * <p>
	 * 根据搜索模式自动选择构建稠密搜索或稀疏搜索请求
	 * </p>
	 * @param embeddingSearchRequest 嵌入搜索请求参数
	 * @param collectionName 集合名称
	 * @param fieldDefinition 字段定义配置
	 * @param metricType 稠密向量距离度量类型
	 * @param sparseMetricType 稀疏向量距离度量类型
	 * @param consistencyLevel 一致性级别
	 * @return 搜索请求对象
	 */
	static SearchReq buildSearchRequest(MilvusEmbeddingSearchRequest embeddingSearchRequest, String collectionName,
			FieldDefinition fieldDefinition, IndexParam.MetricType metricType, IndexParam.MetricType sparseMetricType,
			ConsistencyLevel consistencyLevel) {
		MilvusEmbeddingSearchMode searchMode = embeddingSearchRequest.searchMode();

		if (Objects.equals(searchMode, MilvusEmbeddingSearchMode.DENSE)) {
			// 稠密向量搜索模式
			return createDenseSearchReq(collectionName, embeddingSearchRequest.queryEmbedding(), fieldDefinition,
					metricType, consistencyLevel, embeddingSearchRequest.maxResults(), embeddingSearchRequest.filter());
		}
		else {
			// 稀疏向量搜索模式
			if (embeddingSearchRequest.sparseEmbedding() != null) {
				// 使用预计算的稀疏向量
				return createSparseSearchReq(collectionName, embeddingSearchRequest.sparseEmbedding(), fieldDefinition,
						sparseMetricType, consistencyLevel, embeddingSearchRequest.maxResults(),
						embeddingSearchRequest.filter());
			}
			else {
				// 使用 Milvus 内置 BM25 自动生成稀疏向量
				return createSparseSearchReq(collectionName, embeddingSearchRequest.sparseQueryText(), fieldDefinition,
						sparseMetricType, consistencyLevel, embeddingSearchRequest.maxResults(),
						embeddingSearchRequest.filter());
			}
		}
	}

	/**
	 * 构建混合搜索请求
	 * <p>
	 * 同时使用稠密向量和稀疏向量进行搜索，通过 Ranker 融合结果
	 * </p>
	 * @param embeddingSearchRequest 嵌入搜索请求参数
	 * @param collectionName 集合名称
	 * @param fieldDefinition 字段定义配置
	 * @param metricType 稠密向量距离度量类型
	 * @param sparseMetricType 稀疏向量距离度量类型
	 * @param baseRanker 结果排序融合器
	 * @param consistencyLevel 一致性级别
	 * @return 混合搜索请求对象
	 */
	static HybridSearchReq buildHybridSearchRequest(MilvusEmbeddingSearchRequest embeddingSearchRequest,
			String collectionName, FieldDefinition fieldDefinition, IndexParam.MetricType metricType,
			IndexParam.MetricType sparseMetricType, Function baseRanker, ConsistencyLevel consistencyLevel) {
		return createHybridSearchReq(fieldDefinition, embeddingSearchRequest.queryEmbedding(),
				embeddingSearchRequest.sparseEmbedding(), embeddingSearchRequest.sparseQueryText(), metricType,
				sparseMetricType, embeddingSearchRequest.filter(), embeddingSearchRequest.maxResults(), collectionName,
				baseRanker, consistencyLevel);
	}

	/**
	 * 创建稠密向量搜索请求
	 * @param collectionName 集合名称
	 * @param denseEmbedding 稠密向量嵌入
	 * @param fieldDefinition 字段定义配置
	 * @param metricType 距离度量类型
	 * @param consistencyLevel 一致性级别
	 * @param maxResults 最大返回结果数
	 * @param filter 过滤条件
	 * @return 搜索请求对象
	 */
	static SearchReq createDenseSearchReq(String collectionName, Embedding denseEmbedding,
			FieldDefinition fieldDefinition, IndexParam.MetricType metricType, ConsistencyLevel consistencyLevel,
			int maxResults, Filter filter) {
		SearchReq.SearchReqBuilder builder = SearchReq.builder()
			.collectionName(collectionName)
			.data(Collections.singletonList(new FloatVec(denseEmbedding.vectorAsList())))
			.annsField(fieldDefinition.getVectorFieldName())
			.metricType(metricType)
			.consistencyLevel(consistencyLevel)
			.topK(maxResults)
			.outputFields(Arrays.asList(fieldDefinition.getIdFieldName(), fieldDefinition.getTextFieldName(),
					fieldDefinition.getMetadataFieldName()));

		// 添加元数据过滤条件
		if (filter != null) {
			builder.filter(MilvusMetadataFilterMapper.map(filter, fieldDefinition.getMetadataFieldName()));
		}
		return builder.build();
	}

	/**
	 * 创建稀疏向量搜索请求（使用预计算的稀疏向量）
	 * @param collectionName 集合名称
	 * @param sparseEmbedding 稀疏向量嵌入
	 * @param fieldDefinition 字段定义配置
	 * @param metricType 距离度量类型
	 * @param consistencyLevel 一致性级别
	 * @param maxResults 最大返回结果数
	 * @param filter 过滤条件
	 * @return 搜索请求对象
	 */
	static SearchReq createSparseSearchReq(String collectionName, SparseEmbedding sparseEmbedding,
			FieldDefinition fieldDefinition, IndexParam.MetricType metricType, ConsistencyLevel consistencyLevel,
			int maxResults, Filter filter) {
		SearchReq.SearchReqBuilder builder = SearchReq.builder()
			.collectionName(collectionName)
			.data(Collections.singletonList(new SparseFloatVec(sparseEmbedding.vectorAsSortedMap())))
			.annsField(fieldDefinition.getSparseVectorFieldName())
			.metricType(metricType)
			.consistencyLevel(consistencyLevel)
			.topK(maxResults)
			.outputFields(Arrays.asList(fieldDefinition.getIdFieldName(), fieldDefinition.getTextFieldName(),
					fieldDefinition.getMetadataFieldName()));

		// 添加元数据过滤条件
		if (filter != null) {
			builder.filter(MilvusMetadataFilterMapper.map(filter, fieldDefinition.getMetadataFieldName()));
		}
		return builder.build();
	}

	/**
	 * 创建稀疏向量搜索请求（使用 Milvus BM25 自动生成稀疏向量）
	 * <p>
	 * 此方法使用查询文本，由 Milvus 内置 BM25 函数自动生成稀疏向量
	 * </p>
	 * @param collectionName 集合名称
	 * @param queryText 查询文本
	 * @param fieldDefinition 字段定义配置
	 * @param metricType 距离度量类型（必须为 BM25）
	 * @param consistencyLevel 一致性级别
	 * @param maxResults 最大返回结果数
	 * @param filter 过滤条件
	 * @return 搜索请求对象
	 * @throws IllegalArgumentException 当 metricType 不是 BM25 或 queryText 为空时抛出
	 */
	static SearchReq createSparseSearchReq(String collectionName, String queryText, FieldDefinition fieldDefinition,
			IndexParam.MetricType metricType, ConsistencyLevel consistencyLevel, int maxResults, Filter filter) {
		// 验证参数
		if (metricType != IndexParam.MetricType.BM25) {
			throw new IllegalArgumentException(
					"When using plain text to query sparse embedding, metricType must be BM25 (Milvus built-in).");
		}
		if (queryText == null || queryText.isBlank()) {
			throw new IllegalArgumentException("queryText must not be null or empty");
		}

		SearchReq.SearchReqBuilder builder = SearchReq.builder()
			.collectionName(collectionName)
			.data(Collections.singletonList(new EmbeddedText(queryText))) // 使用
																			// EmbeddedText
																			// 让 Milvus
																			// 自动生成稀疏向量
			.annsField(fieldDefinition.getSparseVectorFieldName())
			.metricType(metricType)
			.consistencyLevel(consistencyLevel)
			.topK(maxResults)
			.outputFields(Arrays.asList(fieldDefinition.getIdFieldName(), fieldDefinition.getTextFieldName(),
					fieldDefinition.getMetadataFieldName()));

		// 添加元数据过滤条件
		if (filter != null) {
			builder.filter(MilvusMetadataFilterMapper.map(filter, fieldDefinition.getMetadataFieldName()));
		}
		return builder.build();
	}

	/**
	 * 创建稠密向量 ANN 搜索请求（用于混合搜索）
	 * @param fieldDefinition 字段定义配置
	 * @param queryEmbedding 查询向量嵌入
	 * @param metricType 距离度量类型
	 * @param filter 过滤条件
	 * @param maxResults 最大返回结果数
	 * @return ANN 搜索请求对象
	 */
	static AnnSearchReq createDenseAnnSearchReq(FieldDefinition fieldDefinition, Embedding queryEmbedding,
			IndexParam.MetricType metricType, Filter filter, int maxResults) {
		AnnSearchReq.AnnSearchReqBuilder builder = AnnSearchReq.builder()
			.vectorFieldName(fieldDefinition.getVectorFieldName())
			.vectors(Collections.singletonList(new FloatVec(queryEmbedding.vectorAsList())))
			.metricType(metricType)
			.topK(maxResults);

		// 添加元数据过滤条件
		if (filter != null) {
			builder.expr(MilvusMetadataFilterMapper.map(filter, fieldDefinition.getMetadataFieldName()));
		}
		return builder.build();
	}

	/**
	 * 创建稀疏向量 ANN 搜索请求（用于混合搜索，使用预计算的稀疏向量）
	 * @param fieldDefinition 字段定义配置
	 * @param sparseEmbedding 稀疏向量嵌入
	 * @param metricType 距离度量类型
	 * @param filter 过滤条件
	 * @param maxResults 最大返回结果数
	 * @return ANN 搜索请求对象
	 */
	static AnnSearchReq createSparseAnnSearchReq(FieldDefinition fieldDefinition, SparseEmbedding sparseEmbedding,
			IndexParam.MetricType metricType, Filter filter, int maxResults) {
		AnnSearchReq.AnnSearchReqBuilder builder = AnnSearchReq.builder()
			.vectorFieldName(fieldDefinition.getSparseVectorFieldName())
			.vectors(Collections.singletonList(new SparseFloatVec(sparseEmbedding.vectorAsSortedMap())))
			.metricType(metricType)
			.topK(maxResults);

		// 添加元数据过滤条件
		if (filter != null) {
			builder.expr(MilvusMetadataFilterMapper.map(filter, fieldDefinition.getMetadataFieldName()));
		}
		return builder.build();
	}

	/**
	 * 创建稀疏向量 ANN 搜索请求（用于混合搜索，使用 Milvus BM25 自动生成稀疏向量）
	 * @param fieldDefinition 字段定义配置
	 * @param queryText 查询文本
	 * @param metricType 距离度量类型（必须为 BM25）
	 * @param filter 过滤条件
	 * @param maxResults 最大返回结果数
	 * @return ANN 搜索请求对象
	 * @throws IllegalArgumentException 当 metricType 不是 BM25 或 queryText 为空时抛出
	 */
	static AnnSearchReq createSparseAnnSearchReq(FieldDefinition fieldDefinition, String queryText,
			IndexParam.MetricType metricType, Filter filter, int maxResults) {
		// 验证参数
		if (metricType != IndexParam.MetricType.BM25) {
			throw new IllegalArgumentException(
					"When using plain text to query sparse embedding, metricType must be BM25 (Milvus built-in).");
		}
		if (queryText == null || queryText.isBlank()) {
			throw new IllegalArgumentException("queryText must not be null or empty");
		}

		// 使用 EmbeddedText 让 Milvus 内置 BM25 函数自动生成稀疏向量
		AnnSearchReq.AnnSearchReqBuilder builder = AnnSearchReq.builder()
			.vectorFieldName(fieldDefinition.getSparseVectorFieldName())
			.vectors(Collections.singletonList(new EmbeddedText(queryText)))
			.metricType(metricType)
			.topK(maxResults);

		// 添加元数据过滤条件
		if (filter != null) {
			builder.expr(MilvusMetadataFilterMapper.map(filter, fieldDefinition.getMetadataFieldName()));
		}
		return builder.build();
	}

	/**
	 * 创建混合搜索请求
	 * <p>
	 * 结合稠密向量搜索和稀疏向量搜索，通过 Ranker 融合排序结果
	 * </p>
	 * @param fieldDefinition 字段定义配置
	 * @param denseEmbedding 稠密向量嵌入
	 * @param sparseEmbedding 稀疏向量嵌入（可为 null，使用 queryText 代替）
	 * @param queryText 查询文本（当 sparseEmbedding 为 null 时使用）
	 * @param metricType 稠密向量距离度量类型
	 * @param sparseMetricType 稀疏向量距离度量类型
	 * @param filter 过滤条件
	 * @param maxResults 最大返回结果数
	 * @param collectionName 集合名称
	 * @param baseRanker 结果排序融合器
	 * @param consistencyLevel 一致性级别
	 * @return 混合搜索请求对象
	 */
	static HybridSearchReq createHybridSearchReq(FieldDefinition fieldDefinition, Embedding denseEmbedding,
			SparseEmbedding sparseEmbedding, String queryText, IndexParam.MetricType metricType,
			IndexParam.MetricType sparseMetricType, Filter filter, int maxResults, String collectionName,
			Function baseRanker, ConsistencyLevel consistencyLevel) {
		// 构建子搜索请求列表
		List<AnnSearchReq> searchRequests = new ArrayList<>();

		// 添加稠密向量搜索请求
		searchRequests.add(createDenseAnnSearchReq(fieldDefinition, denseEmbedding, metricType, filter, maxResults));

		// 添加稀疏向量搜索请求
		if (sparseEmbedding != null) {
			// 使用预计算的稀疏向量
			searchRequests
				.add(createSparseAnnSearchReq(fieldDefinition, sparseEmbedding, sparseMetricType, filter, maxResults));
		}
		else {
			// 使用 Milvus 内置 BM25 自动生成稀疏向量
			searchRequests
				.add(createSparseAnnSearchReq(fieldDefinition, queryText, sparseMetricType, filter, maxResults));
		}

		return HybridSearchReq.builder()
			.collectionName(collectionName)
			.searchRequests(searchRequests)
			.ranker(baseRanker)
			.topK(maxResults)
			.outFields(Arrays.asList(fieldDefinition.getIdFieldName(), fieldDefinition.getTextFieldName(),
					fieldDefinition.getMetadataFieldName()))
			.consistencyLevel(consistencyLevel)
			.build();
	}

	/**
	 * 构建向量查询请求
	 * @param collectionName 集合名称
	 * @param fieldDefinition 字段定义配置
	 * @param rowIds 要查询的行 ID 列表
	 * @param consistencyLevel 一致性级别
	 * @return 查询请求对象
	 */
	static QueryReq buildQueryRequest(String collectionName, FieldDefinition fieldDefinition, List<String> rowIds,
			ConsistencyLevel consistencyLevel) {
		return QueryReq.builder()
			.collectionName(collectionName)
			.filter(buildQueryExpression(rowIds, fieldDefinition.getIdFieldName()))
			.consistencyLevel(consistencyLevel)
			.outputFields(singletonList(fieldDefinition.getVectorFieldName()))
			.limit((long) rowIds.size())
			.build();
	}

	/**
	 * 构建删除请求
	 * @param collectionName 集合名称
	 * @param expr 删除条件表达式
	 * @return 删除请求对象
	 */
	static DeleteReq buildDeleteRequest(String collectionName, String expr) {
		return DeleteReq.builder().collectionName(collectionName).filter(expr).build();
	}

	/**
	 * 构建查询表达式
	 * <p>
	 * 将多个 ID 转换为 Milvus 查询表达式，使用 OR 连接
	 * </p>
	 * @param rowIds 行 ID 列表
	 * @param idFieldName ID 字段名称
	 * @return 查询表达式字符串
	 */
	private static String buildQueryExpression(List<String> rowIds, String idFieldName) {
		return rowIds.stream().map(id -> format("%s == '%s'", idFieldName, id)).collect(joining(" || "));
	}

}
