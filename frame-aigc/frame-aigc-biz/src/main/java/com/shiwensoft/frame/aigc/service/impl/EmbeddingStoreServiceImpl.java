package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiEmbedStoreEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiEmbedStoreMapper;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.handler.rag.EmbeddingStoreFactory;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.neo4j.embedding.Neo4jEmbeddingStore;
import com.shiwensoft.frame.common.zvec.ZvecEmbeddingStore;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import jakarta.annotation.PreDestroy;
import com.shiwensoft.frame.aigc.support.provider.SimpleEmbeddingProvider;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 嵌入向量存储服务实现类
 * <p>
 * 管理不同集合的向量存储实例 支持多种向量数据库类型 提供缓存机制优化访问性能
 *
 * @author frame
 * @date 2024/9/26
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmbeddingStoreServiceImpl implements EmbeddingStoreService {

	/**
	 * 嵌入存储实例缓存 避免重复创建存储实例
	 */
	public final static Map<String, EmbeddingStore<TextSegment>> EMBEDDING_STORE_MAP = new ConcurrentHashMap<>();

	// 锁对象与集合保持稳定映射，删除缓存时不能移除锁，否则等待线程可能使用不同的锁。
	private final Map<String, Object> collectionLocks = new ConcurrentHashMap<>();

	private volatile boolean closing;

	/**
	 * 嵌入存储工厂集合 按存储类型创建对应实例
	 */
	private final Map<String, EmbeddingStoreFactory> embeddingStoreFactoryMap;

	/**
	 * 嵌入存储配置数据访问层
	 */
	private final AiEmbedStoreMapper aiEmbedStoreMapper;

	/**
	 * 数据集数据访问层
	 */
	private final AiDatasetMapper aiDatasetMapper;

	/**
	 * AI 知识库配置，包含本地 Zvec 存储路径。
	 */
	private final AiKnowledgeProperties aiKnowledgeProperties;

	/**
	 * 获取嵌入存储实例
	 * <p>
	 * 优先从缓存获取，缓存未命中则创建新实例 根据数据集配置选择对应的存储类型 当未配置外部向量库时，自动回退到本地 Zvec 持久化实现。
	 * @param collectionName 集合名称
	 * @return 嵌入存储实例
	 * @throws IllegalStateException 缓存未命中且服务已关闭、指定配置不存在或没有匹配的存储实现时抛出
	 */
	@Override
	public EmbeddingStore<TextSegment> embeddingStore(String collectionName) {
		// 缓存命中不进锁，避免外部向量库建连阻塞所有检索。
		EmbeddingStore<TextSegment> cached = EMBEDDING_STORE_MAP.get(collectionName);
		return cached != null ? cached : createEmbeddingStore(collectionName);
	}

	@SneakyThrows
	private EmbeddingStore<TextSegment> createEmbeddingStore(String collectionName) {
		synchronized (collectionLocks.computeIfAbsent(collectionName, ignored -> new Object())) {
			if (closing) {
				throw new IllegalStateException("向量存储服务正在关闭");
			}
			EmbeddingStore<TextSegment> embeddingStore = EMBEDDING_STORE_MAP.get(collectionName);

			if (Objects.nonNull(embeddingStore)) {
				return embeddingStore;
			}

			// 根据ID 查询知识库
			AiDatasetEntity aiDatasetEntity = aiDatasetMapper.selectOne(
					Wrappers.<AiDatasetEntity>lambdaQuery().eq(AiDatasetEntity::getCollectionName, collectionName),
					false);

			// 知识库不存在
			AiEmbedStoreEntity embedStoreEntity = null;
			if (Objects.isNull(aiDatasetEntity)) {
				aiDatasetEntity = new AiDatasetEntity();
				aiDatasetEntity.setCollectionName(collectionName);
				// 使用默认向量库配置
				embedStoreEntity = aiEmbedStoreMapper.selectOne(Wrappers.<AiEmbedStoreEntity>lambdaQuery()
					.eq(AiEmbedStoreEntity::getDefaultStore, YesNoEnum.YES.getCode()), false);
			}
			else if (Objects.nonNull(aiDatasetEntity.getStoreId())) {
				embedStoreEntity = aiEmbedStoreMapper.selectOne(Wrappers.<AiEmbedStoreEntity>lambdaQuery()
					.eq(AiEmbedStoreEntity::getStoreId, aiDatasetEntity.getStoreId()), false);
				if (Objects.isNull(embedStoreEntity)) {
					throw new IllegalStateException("知识库指定的向量库配置不存在: " + aiDatasetEntity.getStoreId());
				}
			}

			// 没有配置信息，使用本地 Zvec 存储
			if (Objects.isNull(embedStoreEntity)) {
				embeddingStore = createLocalEmbeddingStore(collectionName);
				EMBEDDING_STORE_MAP.put(collectionName, embeddingStore);
				return embeddingStore;
			}

			for (EmbeddingStoreFactory storeFactory : embeddingStoreFactoryMap.values()) {
				if (storeFactory.support(embedStoreEntity.getStoreType())) {
					embeddingStore = storeFactory.createEmbeddingStore(embedStoreEntity, aiDatasetEntity);
					break;
				}
			}

			if (embeddingStore == null) {
				throw new IllegalStateException("未找到向量存储实现: " + collectionName);
			}
			EMBEDDING_STORE_MAP.put(collectionName, embeddingStore);
			return embeddingStore;
		}
	}

	/**
	 * 根据嵌入存储实体和模型实体获取对应的嵌入存储实例
	 * @param collectionName 集合名称
	 * @param embedStoreEntity 嵌入存储配置实体
	 * @param modelEntity AI模型配置实体
	 * @return 文本片段的嵌入存储实例
	 * @throws IllegalStateException 缓存未命中且服务已关闭或没有匹配的存储实现时抛出
	 */
	@Override
	public EmbeddingStore<TextSegment> embeddingStore(String collectionName, AiEmbedStoreEntity embedStoreEntity,
			AiModelEntity modelEntity) {
		EmbeddingStore<TextSegment> cached = EMBEDDING_STORE_MAP.get(collectionName);
		return cached != null ? cached : createEmbeddingStore(collectionName, embedStoreEntity, modelEntity);
	}

	@SneakyThrows
	private EmbeddingStore<TextSegment> createEmbeddingStore(String collectionName, AiEmbedStoreEntity embedStoreEntity,
			AiModelEntity modelEntity) {
		synchronized (collectionLocks.computeIfAbsent(collectionName, ignored -> new Object())) {
			if (closing) {
				throw new IllegalStateException("向量存储服务正在关闭");
			}
			EmbeddingStore<TextSegment> embeddingStore = EMBEDDING_STORE_MAP.get(collectionName);

			if (Objects.nonNull(embeddingStore)) {
				return embeddingStore;
			}

			// 使用工厂创建嵌入存储实例
			for (EmbeddingStoreFactory storeFactory : embeddingStoreFactoryMap.values()) {
				if (storeFactory.support(embedStoreEntity.getStoreType())) {
					embeddingStore = storeFactory.createEmbeddingStore(embedStoreEntity, collectionName,
							modelEntity.getDimensions());
					break;
				}
			}

			if (embeddingStore == null) {
				throw new IllegalStateException("未找到向量存储实现: " + collectionName);
			}
			EMBEDDING_STORE_MAP.put(collectionName, embeddingStore);
			return embeddingStore;
		}
	}

	/**
	 * 配置删除提交后失效指定集合的进程内缓存，不删除任何持久化向量数据。
	 * <p>
	 * 与实例创建共用集合锁，等待已开始的初始化退出后再移除缓存， 防止初始化把已删除配置对应的实例重新放回缓存。本地实例关闭以释放目录锁，持久化数据保留。
	 * @param collectionName 配置所关联的集合名称
	 */
	@Override
	public void evictEmbeddingStore(String collectionName) {
		synchronized (collectionLocks.computeIfAbsent(collectionName, ignored -> new Object())) {
			EmbeddingStore<TextSegment> store = EMBEDDING_STORE_MAP.remove(collectionName);
			if (store instanceof ZvecEmbeddingStore local) {
				local.close();
			}
		}
	}

	/**
	 * 删除嵌入存储缓存
	 * <p>
	 * 从缓存中移除指定集合的存储实例。
	 * <p>
	 * 对于本地 Zvec fallback，会同时物理删除 collection， 以便模型维度变化后能够按新 schema 重建。
	 * @param name 集合名称
	 * @throws IllegalStateException 服务已关闭或本地集合无法打开、删除时抛出
	 */
	@Override
	public void deleteEmbeddingStore(String name) {
		synchronized (collectionLocks.computeIfAbsent(name, ignored -> new Object())) {
			if (closing) {
				throw new IllegalStateException("向量存储服务正在关闭");
			}
			EmbeddingStore<TextSegment> embeddingStore = EMBEDDING_STORE_MAP.remove(name);
			if (Objects.isNull(embeddingStore)
					&& ZvecEmbeddingStore.collectionExists(aiKnowledgeProperties.getZvec().getUri(), name)) {
				embeddingStore = createLocalEmbeddingStore(name);
			}
			if (embeddingStore instanceof ZvecEmbeddingStore zvecEmbeddingStore) {
				try (zvecEmbeddingStore) {
					zvecEmbeddingStore.deleteCollection();
				}
			}
		}
	}

	/**
	 * 批量删除向量数据
	 * <p>
	 * 从指定集合中删除多个向量 根据向量ID列表执行批量删除操作
	 * @param collectionName 集合名称
	 * @param idList 要删除的向量ID列表
	 */
	@Override
	@SneakyThrows
	public void delete(String collectionName, List<String> idList) {
		if (CollUtil.isEmpty(idList)) {
			return;
		}
		this.embeddingStore(collectionName).removeAll(idList);
	}

	/**
	 * 按文档ID删除图谱数据
	 * <p>
	 * 仅对 Neo4j 存储有效，使用 DETACH DELETE 同时删除节点和关系
	 * @param collectionName 集合名称
	 * @param documentId 文档ID
	 */
	@Override
	public void deleteByDocumentId(String collectionName, Long documentId) {
		EmbeddingStore<TextSegment> embeddingStore = this.embeddingStore(collectionName);

		// 同时清理向量节点和摘要父节点
		if (embeddingStore instanceof Neo4jEmbeddingStore neo4jStore) {
			neo4jStore.removeByDocumentId(documentId.toString());
		}
	}

	/**
	 * 创建本地 Zvec 向量存储。
	 * @param collectionName 集合名称
	 * @return Zvec 向量存储实例
	 */
	private EmbeddingStore<TextSegment> createLocalEmbeddingStore(String collectionName) {
		return ZvecEmbeddingStore.builder()
			.uri(aiKnowledgeProperties.getZvec().getUri())
			.metadataKeys(Set.of("datasetId", "documentId", "type", "sliceId", "groupId", "sourceType", "recordId"))
			.collectionName(collectionName)
			.build();
	}

	/**
	 * 终止本服务并释放已打开的本地 Zvec 句柄和共享语义路由存储，保留磁盘向量数据。
	 * <p>
	 * 容器销毁时调用；关闭后本实例不再创建或删除集合。单个本地集合关闭失败时记录日志， 继续关闭其余集合。需要重新打开持久化数据时，应使用新的服务实例。
	 */
	@PreDestroy
	public synchronized void closeLocalStores() {
		closing = true;
		collectionLocks.forEach((name, lock) -> {
			synchronized (lock) {
				EmbeddingStore<TextSegment> store = EMBEDDING_STORE_MAP.remove(name);
				if (store instanceof ZvecEmbeddingStore local) {
					try {
						local.close();
					}
					catch (RuntimeException e) {
						// 单个集合关闭失败不影响其余句柄释放。
						log.warn("关闭 Zvec 集合失败", e);
					}
				}
			}
		});
		EMBEDDING_STORE_MAP.clear();
		SimpleEmbeddingProvider.closeStore();
	}

}
