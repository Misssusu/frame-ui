package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.entity.AiEmbedStoreEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingStore;

import java.util.List;

/**
 * 向量存储服务接口：提供向量数据库的管理功能，支持文本向量的存储、检索和删除
 *
 * @author frame
 * @date 2025/08/04
 */
public interface EmbeddingStoreService {

	/**
	 * 获取向量存储实例 根据集合名称获取对应的向量存储对象，用于后续的向量操作
	 * @param collectionName 向量集合名称，通常对应一个知识库或文档集
	 * @return 返回文本段向量存储对象
	 */
	EmbeddingStore<TextSegment> embeddingStore(String collectionName);

	/**
	 * 根据嵌入存储实体和模型实体获取对应的嵌入存储实例
	 * @param collectionName 集合名称
	 * @param embedStoreEntity 嵌入存储配置实体
	 * @param modelEntity AI模型配置实体
	 * @return 文本片段的嵌入存储实例
	 */
	EmbeddingStore<TextSegment> embeddingStore(String collectionName, AiEmbedStoreEntity embedStoreEntity,
			AiModelEntity modelEntity);

	/**
	 * 批量删除向量数据 从指定集合中删除多个向量记录
	 * @param collectionName 向量集合名称
	 * @param idList 待删除的向量ID列表
	 */
	void delete(String collectionName, List<String> idList);

	/**
	 * 失效指定集合的进程内存储缓存，保留所有持久化向量数据。
	 * <p>
	 * 在配置删除事务提交后调用；与集合初始化互斥，返回后下一次获取将重新解析配置。 本地实例将关闭并释放目录锁，调用方不得继续使用已失效实例；本方法不清空向量。
	 * @param collectionName 配置所关联的集合名称
	 */
	void evictEmbeddingStore(String collectionName);

	/**
	 * 删除本地向量集合及数据，并移除存储缓存；外部向量库仅移除缓存。
	 * @param name 向量集合名称
	 */
	void deleteEmbeddingStore(String name);

	/**
	 * 按文档ID删除图谱数据（Neo4j）
	 * @param collectionName 向量集合名称
	 * @param documentId 文档ID
	 */
	void deleteByDocumentId(String collectionName, Long documentId);

}
