package com.shiwensoft.frame.aigc.support.handler.rag;

import com.shiwensoft.frame.aigc.constant.EmbedStoreSupportEnums;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiEmbedStoreEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.milvus.MilvusEmbeddingStore;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import io.milvus.v2.client.RetryConfig;
import io.milvus.v2.common.ConsistencyLevel;
import io.milvus.v2.common.IndexParam;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Milvus 向量数据库工厂类
 * <p>
 * 负责创建和配置 Milvus 向量存储实例。
 * Milvus 是一个开源的、高性能的向量数据库，专为 AI 应用设计，
 * 支持稠密向量搜索、稀疏向量搜索（BM25）以及混合搜索。
 * </p>
 *
 * @author frame
 * @date 2025/2/11
 */
@Service
@RequiredArgsConstructor
public class MilvusEmbeddingStoreFactory implements EmbeddingStoreFactory {

	/**
	 * 建立 Milvus 客户端连接的超时时间（毫秒）。
	 * <p>
	 * 取较短超时，避免向量库不可达时建连长时间阻塞请求线程；
	 * 未单独配置时统一使用该默认值。
	 * </p>
	 */
	private static final long DEFAULT_CONNECT_TIMEOUT_MS = 1000L;

	/**
	 * Milvus RPC 重试的总超时时间（毫秒）。
	 * <p>
	 * 限制单次调用在失败重试上的最长等待，避免网络抖动时拖垮检索/写入链路；
	 * 与 SDK {@link RetryConfig} 的 maxRetryTimeoutMs 语义一致。
	 * </p>
	 */
	private static final long DEFAULT_MAX_RETRY_TIMEOUT_MS = 3000L;

	private final ModelProvider modelProvider;

	/**
	 * 判断是否支持 Milvus 类型的向量存储
	 * @param storeType 向量存储类型
	 * @return 如果是 MILVUS 类型返回 true，否则返回 false
	 */
	@Override
	public boolean support(String storeType) {
		return EmbedStoreSupportEnums.MILVUS.getType().equals(storeType);
	}

	/**
	 * 创建 Milvus 向量存储实例
	 * <p>
	 * 配置向量维度、索引类型、相似度计算方式等参数，
	 * 默认启用 BM25 稀疏向量模式以支持混合搜索
	 * </p>
	 * @param embedStoreEntity 向量存储配置实体，包含连接 URI、API 密钥等信息
	 * @param aiDatasetEntity AI 数据集实体，包含集合名称、嵌入模型等信息
	 * @return 配置好的 Milvus 向量存储实例
	 * @throws Exception 创建过程中可能出现的异常
	 */
	@Override
	public EmbeddingStore<TextSegment> createEmbeddingStore(AiEmbedStoreEntity embedStoreEntity,
			AiDatasetEntity aiDatasetEntity) throws Exception {

		DimensionAwareEmbeddingModel embeddingModel = modelProvider
			.getEmbeddingModel(aiDatasetEntity.getEmbeddingModel());

		return MilvusEmbeddingStore.builder()
			.collectionName(aiDatasetEntity.getCollectionName())
			.dimension(embeddingModel.dimension())
			.indexType(IndexParam.IndexType.FLAT)
			.metricType(IndexParam.MetricType.COSINE)
			.uri(embedStoreEntity.getUri())
			.token(embedStoreEntity.getApiKey())
			// 连接与 RPC 重试超时，避免向量库不可用时请求长时间挂起
			.connectTimeoutMs(DEFAULT_CONNECT_TIMEOUT_MS)
			.retryConfig(defaultRetryConfig())
			.consistencyLevel(ConsistencyLevel.EVENTUALLY)
			.retrieveEmbeddingsOnSearch(false)
			.autoFlushOnInsert(false)
			.databaseName(embedStoreEntity.getExtData())
			.idFieldName(AiSliceEntity.Fields.sliceId)
			.textFieldName("doc_content")
			.metadataFieldName("metadata")
			.vectorFieldName("vector")
			.sparseVectorFieldName("sparse_vector")
			.sparseMode(MilvusEmbeddingStore.MilvusSparseMode.BM25)
			.build();
	}

	/**
	 * 创建 Milvus 向量存储实例
	 * <p>
	 * 使用指定的集合名称和维度创建向量存储，
	 * 默认启用 BM25 稀疏向量模式以支持混合搜索
	 * </p>
	 * @param embedStoreEntity 向量存储配置实体，包含连接 URI、API 密钥等信息
	 * @param collectionName 集合名称
	 * @param dimension 向量维度
	 * @return 配置好的 Milvus 向量存储实例
	 * @throws Exception 创建过程中可能出现的异常
	 */
	@Override
	public EmbeddingStore<TextSegment> createEmbeddingStore(AiEmbedStoreEntity embedStoreEntity, String collectionName,
			Integer dimension) throws Exception {

		return MilvusEmbeddingStore.builder()
			.collectionName(collectionName)
			.dimension(dimension)
			.indexType(IndexParam.IndexType.FLAT)
			.metricType(IndexParam.MetricType.COSINE)
			.uri(embedStoreEntity.getUri())
			.token(embedStoreEntity.getApiKey())
			// 连接与 RPC 重试超时，避免向量库不可用时请求长时间挂起
			.connectTimeoutMs(DEFAULT_CONNECT_TIMEOUT_MS)
			.retryConfig(defaultRetryConfig())
			.consistencyLevel(ConsistencyLevel.EVENTUALLY)
			.retrieveEmbeddingsOnSearch(false)
			.autoFlushOnInsert(false)
			.databaseName(embedStoreEntity.getExtData())
			.idFieldName(AiSliceEntity.Fields.sliceId)
			.textFieldName("doc_content")
			.metadataFieldName("metadata")
			.vectorFieldName("vector")
			.sparseVectorFieldName("sparse_vector")
			.sparseMode(MilvusEmbeddingStore.MilvusSparseMode.BM25)
			.build();
	}

	/**
	 * 构建默认的 Milvus RPC 重试策略。
	 * <p>
	 * 仅设置总重试超时 {@link #DEFAULT_MAX_RETRY_TIMEOUT_MS}，其余（重试次数、退避间隔等）沿用 SDK 默认值。
	 * </p>
	 * @return 默认重试配置
	 */
	private static RetryConfig defaultRetryConfig() {
		return RetryConfig.builder().maxRetryTimeoutMs(DEFAULT_MAX_RETRY_TIMEOUT_MS).build();
	}

}
