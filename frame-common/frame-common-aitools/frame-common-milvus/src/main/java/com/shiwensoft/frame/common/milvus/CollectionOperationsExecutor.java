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
import io.milvus.common.clientenum.FunctionType;
import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.common.ConsistencyLevel;
import io.milvus.v2.common.DataType;
import io.milvus.v2.common.IndexParam;
import io.milvus.v2.service.collection.request.CreateCollectionReq;
import io.milvus.v2.service.collection.request.DropCollectionReq;
import io.milvus.v2.service.collection.request.HasCollectionReq;
import io.milvus.v2.service.index.request.CreateIndexReq;
import io.milvus.v2.service.utility.request.FlushReq;
import io.milvus.v2.service.vector.request.HybridSearchReq;
import io.milvus.v2.service.vector.request.InsertReq;
import io.milvus.v2.service.vector.request.QueryReq;
import io.milvus.v2.service.vector.request.SearchReq;
import io.milvus.v2.service.vector.response.InsertResp;
import io.milvus.v2.service.vector.response.QueryResp;
import io.milvus.v2.service.vector.response.SearchResp;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static com.shiwensoft.frame.common.milvus.CollectionRequestBuilder.*;

/**
 * Milvus 集合操作执行器
 * <p>
 * 封装了与 Milvus 向量数据库交互的核心操作，包括：
 * <ul>
 *     <li>集合的创建、删除、检查存在性</li>
 *     <li>索引的创建</li>
 *     <li>向量数据的插入、查询、删除</li>
 *     <li>向量搜索（普通搜索和混合搜索）</li>
 * </ul>
 * </p>
 *
 * @author frame
 * @since 2024/12/01
 */
class CollectionOperationsExecutor {

	/**
	 * 刷新集合数据到持久化存储
	 * <p>
	 * 将内存中的数据强制写入磁盘，确保数据持久化
	 * </p>
	 *
	 * @param milvusClientV2 Milvus 客户端实例
	 * @param collectionName 集合名称
	 * @throws RequestToMilvusFailedException 当刷新操作失败时抛出
	 */
	static void flush(MilvusClientV2 milvusClientV2, String collectionName) {
		try {
			FlushReq request = buildFlushRequest(collectionName);
			milvusClientV2.flush(request);
		}
		catch (Exception ex) {
			throw new RequestToMilvusFailedException("Failed to flush collection of Milvus", ex);
		}
	}

	/**
	 * 检查集合是否存在
	 *
	 * @param milvusClientV2 Milvus 客户端实例
	 * @param collectionName 集合名称
	 * @return 如果集合存在返回 true，否则返回 false
	 * @throws RequestToMilvusFailedException 当检查操作失败时抛出
	 */
	static boolean hasCollection(MilvusClientV2 milvusClientV2, String collectionName) {
		try {
			HasCollectionReq req = buildHasCollectionRequest(collectionName);
			return milvusClientV2.hasCollection(req);
		}
		catch (Exception ex) {
			throw new RequestToMilvusFailedException("Failed to check if collection exists", ex);
		}
	}

	/**
	 * 创建 Milvus 集合
	 * <p>
	 * 创建包含以下字段的集合：
	 * <ul>
	 *     <li>ID 字段：主键，VarChar 类型，最大长度 36</li>
	 *     <li>文本字段：VarChar 类型，最大长度 65535，启用分词器</li>
	 *     <li>元数据字段：JSON 类型</li>
	 *     <li>稀疏向量字段：SparseFloatVector 类型</li>
	 *     <li>稠密向量字段：FloatVector 类型</li>
	 * </ul>
	 * </p>
	 *
	 * @param milvusClientV2  Milvus 客户端实例
	 * @param collectionName  集合名称
	 * @param fieldDefinition 字段定义配置
	 * @param dimension       向量维度
	 * @param sparseMode      稀疏向量模式（BM25 或 CUSTOM）
	 * @throws RequestToMilvusFailedException 当创建集合失败时抛出
	 */
	static void createCollection(MilvusClientV2 milvusClientV2, String collectionName, FieldDefinition fieldDefinition,
			int dimension, MilvusEmbeddingStore.MilvusSparseMode sparseMode) {
		try {
			// 定义集合的字段结构
			List<CreateCollectionReq.FieldSchema> fields = List.of(
					// ID 字段：主键，UUID 格式
					CreateCollectionReq.FieldSchema.builder()
						.name(fieldDefinition.getIdFieldName())
						.dataType(DataType.VarChar)
						.maxLength(36)
						.isPrimaryKey(true)
						.autoID(false)
						.build(),
					// 文本字段：存储原始文本内容，启用标准分词器用于全文检索
					CreateCollectionReq.FieldSchema.builder()
						.name(fieldDefinition.getTextFieldName())
						.dataType(DataType.VarChar)
						.maxLength(65535)
						.enableAnalyzer(true)
						.analyzerParams(Map.of("type", "chinese"))
						.enableMatch(true)
						.build(),
					// 元数据字段：存储额外的键值对信息
					CreateCollectionReq.FieldSchema.builder()
						.name(fieldDefinition.getMetadataFieldName())
						.dataType(DataType.JSON)
						.build(),
					// 稀疏向量字段：用于 BM25 或自定义稀疏检索
					CreateCollectionReq.FieldSchema.builder()
						.name(fieldDefinition.getSparseVectorFieldName())
						.dataType(DataType.SparseFloatVector)
						.build(),
					// 稠密向量字段：存储嵌入向量
					CreateCollectionReq.FieldSchema.builder()
						.name(fieldDefinition.getVectorFieldName())
						.dataType(DataType.FloatVector)
						.dimension(dimension)
						.build());

			// 根据稀疏模式构建 Schema
			CreateCollectionReq.CollectionSchema schema;
			if (sparseMode == MilvusEmbeddingStore.MilvusSparseMode.BM25) {
				// BM25 模式：使用 Milvus 内置的 BM25 函数自动生成稀疏向量
				List<CreateCollectionReq.Function> functions = List.of(CreateCollectionReq.Function.builder()
					.functionType(FunctionType.BM25)
					.name("bm25_text_to_sparse")
					.inputFieldNames(List.of(fieldDefinition.getTextFieldName()))
					.outputFieldNames(List.of(fieldDefinition.getSparseVectorFieldName()))
					.build());
				schema = CreateCollectionReq.CollectionSchema.builder()
					.fieldSchemaList(fields)
					.functionList(functions)
					.build();
			}
			else {
				// CUSTOM 模式：用户自行提供稀疏向量
				schema = CreateCollectionReq.CollectionSchema.builder().fieldSchemaList(fields).build();
			}

			// 创建集合请求
			CreateCollectionReq req = CreateCollectionReq.builder()
				.collectionName(collectionName)
				.collectionSchema(schema)
				.numShards(2) // 设置分片数为 2，提高并发性能
				.build();

			milvusClientV2.createCollection(req);
		}
		catch (Exception ex) {
			throw new RequestToMilvusFailedException("Failed to create collection of Milvus", ex);
		}
	}

	/**
	 * 删除 Milvus 集合
	 *
	 * @param milvusClientV2 Milvus 客户端实例
	 * @param collectionName 要删除的集合名称
	 * @throws RequestToMilvusFailedException 当删除操作失败时抛出
	 */
	static void dropCollection(MilvusClientV2 milvusClientV2, String collectionName) {
		try {
			DropCollectionReq request = buildDropCollectionRequest(collectionName);
			milvusClientV2.dropCollection(request);
		}
		catch (Exception ex) {
			throw new RequestToMilvusFailedException("Failed to drop collection of Milvus", ex);
		}
	}

	/**
	 * 为集合创建向量索引
	 * <p>
	 * 索引是提高向量搜索性能的关键，不同的索引类型适用于不同的场景
	 * </p>
	 *
	 * @param milvusClientV2  Milvus 客户端实例
	 * @param collectionName  集合名称
	 * @param vectorFieldName 要创建索引的向量字段名称
	 * @param indexType       索引类型（如 FLAT、IVF_FLAT、HNSW 等）
	 * @param metricType      距离度量类型（如 COSINE、IP、L2 等）
	 * @throws RequestToMilvusFailedException 当创建索引失败时抛出
	 */
	static void createIndex(MilvusClientV2 milvusClientV2, String collectionName, String vectorFieldName,
			IndexParam.IndexType indexType, IndexParam.MetricType metricType) {
		try {
			// 构建索引参数
			IndexParam indexParam = IndexParam.builder()
				.fieldName(vectorFieldName)
				.indexType(indexType)
				.metricType(metricType)
				.build();

			// 创建索引请求
			CreateIndexReq req = CreateIndexReq.builder()
				.collectionName(collectionName)
				.indexParams(Collections.singletonList(indexParam))
				.build();

			milvusClientV2.createIndex(req);
		}
		catch (Exception ex) {
			throw new RequestToMilvusFailedException("Failed to create index of Milvus", ex);
		}
	}

	/**
	 * 向集合中插入数据
	 *
	 * @param milvusClientV2 Milvus 客户端实例
	 * @param collectionName 集合名称
	 * @param rows           要插入的数据行列表，每行是一个 JsonObject
	 * @throws RequestToMilvusFailedException 当插入失败或插入数量不匹配时抛出
	 */
	static void insert(MilvusClientV2 milvusClientV2, String collectionName, List<JsonObject> rows) {
		try {
			InsertReq request = buildInsertRequest(collectionName, rows);
			InsertResp resp = milvusClientV2.insert(request);

			// 验证插入结果
			if (resp == null || resp.getInsertCnt() < rows.size()) {
				throw new RequestToMilvusFailedException(
						String.format("Expected to insert %d rows, but got %d.", rows.size(),
								resp == null ? 0L : resp.getInsertCnt()));
			}
		}
		catch (Exception ex) {
			throw new RequestToMilvusFailedException("Failed to insert into Milvus", ex);
		}
	}

	/**
	 * 将集合加载到内存中
	 * <p>
	 * 在执行搜索操作之前，必须先将集合加载到内存中
	 * </p>
	 *
	 * @param milvusClientV2 Milvus 客户端实例
	 * @param collectionName 集合名称
	 * @throws RequestToMilvusFailedException 当加载操作失败时抛出
	 */
	static void loadCollectionInMemory(MilvusClientV2 milvusClientV2, String collectionName) {
		try {
			milvusClientV2.loadCollection(buildLoadCollectionInMemoryRequest(collectionName));
		}
		catch (Exception ex) {
			throw new RequestToMilvusFailedException("Failed to load collection of Milvus", ex);
		}
	}

	/**
	 * 执行普通向量搜索
	 * <p>
	 * 支持稠密向量搜索或稀疏向量搜索
	 * </p>
	 *
	 * @param client    Milvus 客户端实例
	 * @param searchReq 搜索请求参数
	 * @return 搜索结果
	 * @throws RequestToMilvusFailedException 当搜索操作失败时抛出
	 */
	static SearchResp search(MilvusClientV2 client, SearchReq searchReq) {
		try {
			return client.search(searchReq);
		}
		catch (Exception ex) {
			throw new RequestToMilvusFailedException("Failed to search Milvus", ex);
		}
	}

	/**
	 * 执行混合向量搜索
	 * <p>
	 * 同时使用稠密向量和稀疏向量进行搜索，通过 Ranker 融合结果
	 * </p>
	 *
	 * @param client          Milvus 客户端实例
	 * @param hybridSearchReq 混合搜索请求参数
	 * @return 搜索结果
	 * @throws RequestToMilvusFailedException 当搜索操作失败时抛出
	 */
	static SearchResp search(MilvusClientV2 client, HybridSearchReq hybridSearchReq) {
		try {
			return client.hybridSearch(hybridSearchReq);
		}
		catch (Exception ex) {
			throw new RequestToMilvusFailedException("Failed to hybrid search Milvus", ex);
		}
	}

	/**
	 * 根据 ID 查询向量数据
	 *
	 * @param milvusClientV2   Milvus 客户端实例
	 * @param collectionName   集合名称
	 * @param fieldDefinition  字段定义配置
	 * @param rowIds           要查询的行 ID 列表
	 * @param consistencyLevel 一致性级别
	 * @return 查询结果
	 * @throws RequestToMilvusFailedException 当查询操作失败时抛出
	 */
	static QueryResp queryForVectors(MilvusClientV2 milvusClientV2, String collectionName,
			FieldDefinition fieldDefinition, List<String> rowIds, ConsistencyLevel consistencyLevel) {
		try {
			QueryReq request = buildQueryRequest(collectionName, fieldDefinition, rowIds, consistencyLevel);
			return milvusClientV2.query(request);
		}
		catch (Exception ex) {
			throw new RequestToMilvusFailedException("Failed to query Milvus", ex);
		}
	}

	/**
	 * 根据表达式删除向量数据
	 *
	 * @param milvusClientV2 Milvus 客户端实例
	 * @param collectionName 集合名称
	 * @param expr           删除条件表达式
	 * @throws RequestToMilvusFailedException 当删除操作失败时抛出
	 */
	static void removeForVector(MilvusClientV2 milvusClientV2, String collectionName, String expr) {
		try {
			milvusClientV2.delete(buildDeleteRequest(collectionName, expr));
		}
		catch (Exception ex) {
			throw new RequestToMilvusFailedException("Failed to delete from Milvus", ex);
		}
	}

}
