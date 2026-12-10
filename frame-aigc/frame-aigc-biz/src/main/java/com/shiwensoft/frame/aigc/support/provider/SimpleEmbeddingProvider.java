package com.shiwensoft.frame.aigc.support.provider;

import cn.hutool.extra.spring.SpringUtil;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.common.zvec.ZvecEmbeddingStore;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.logical.And;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Set;

/**
 * Simple 内置语义向量提供者。
 * <p>
 * 该组件用于函数路由、数据源识别、知识库选择等快速内置语义场景， 直接管理本地嵌入式 {@link ZvecEmbeddingStore}，不再依赖 通用
 * {@code EmbeddingStoreService} 的 collection fallback 逻辑。集合重置会使在途向量写入失效，
 * 远程模型调用不持有集合生命周期锁。
 *
 * @author frame
 * @date 2025/03/21
 */
@Slf4j
@UtilityClass
public class SimpleEmbeddingProvider {

	/**
	 * Simple 内置语义向量 collection 名称。
	 */
	private static final String SIMPLE_COLLECTION_NAME = "AI_SIMPLE_EMBED_COLLECTION";

	/**
	 * 临时 ID 常量，用于快速语义路由场景。
	 */
	public static final String TEMP_ID = "tempId";

	private static final Object STORE_LOCK = new Object();

	private static volatile ZvecEmbeddingStore simpleEmbeddingStore;

	/** 集合写入代次；仅在 STORE_LOCK 内读取和修改。 */
	private static long storeGeneration;

	/**
	 * 使用默认模型生成向量并写入 Simple 内置存储；没有可用模型时不写入。
	 * <p>
	 * 向量生成期间若集合已重置或关闭，则拒绝该次写入，防止旧模型向量污染新集合。
	 * @param textSegment 要存储的文本段，不可为 null
	 * @throws IllegalStateException 集合代次已变更或存储不可写；代次变更时调用方可重新发起操作
	 */
	public void add(TextSegment textSegment) {
		long generation;
		synchronized (STORE_LOCK) {
			generation = storeGeneration;
		}
		DimensionAwareEmbeddingModel embeddingModel = getEmbeddingModel();
		if (Objects.isNull(embeddingModel)) {
			return;
		}

		Response<Embedding> embeddingResponse = embeddingModel.embed(textSegment.text());
		Embedding embedding = embeddingResponse.content();
		synchronized (STORE_LOCK) {
			if (generation != storeGeneration) {
				throw new IllegalStateException("Simple 向量集合已重置或关闭，请重试写入");
			}
			simpleStore().add(embedding, textSegment);
		}
	}

	/**
	 * 使用默认搜索配置执行语义检索。
	 * @param text 搜索文本
	 * @param filters 按 AND 合并的过滤条件，数组不可为 null，null 元素被忽略
	 * @return 检索结果；没有可用向量模型时返回 null
	 * @throws IllegalStateException 集合维度不匹配或存储已关闭
	 */
	public EmbeddingSearchResult<TextSegment> search(String text, Filter... filters) {
		AiKnowledgeProperties properties = SpringUtil.getBean(AiKnowledgeProperties.class);
		return search(text, properties.getInMemorySearch().getTopK(), properties.getInMemorySearch().getMinScore(),
				filters);
	}

	/**
	 * 执行自定义参数的语义检索。
	 * @param text 搜索文本
	 * @param topK 返回结果数量
	 * @param minScore 最低相似度分数
	 * @param filters 按 AND 合并的过滤条件，数组不可为 null，null 元素被忽略
	 * @return 检索结果；没有可用向量模型时返回 null
	 * @throws IllegalStateException 集合维度不匹配或存储已关闭
	 */
	public EmbeddingSearchResult<TextSegment> search(String text, int topK, double minScore, Filter... filters) {
		DimensionAwareEmbeddingModel embeddingModel = getEmbeddingModel();
		if (Objects.isNull(embeddingModel)) {
			return null;
		}

		Embedding embedding = embeddingModel.embed(text).content();
		EmbeddingSearchRequest.EmbeddingSearchRequestBuilder builder = EmbeddingSearchRequest.builder()
			.queryEmbedding(embedding)
			.query(text)
			.minScore(minScore)
			.maxResults(topK);

		Filter combined = null;
		for (Filter filter : filters) {
			if (Objects.nonNull(filter)) {
				combined = Objects.isNull(combined) ? filter : new And(combined, filter);
			}
		}
		builder.filter(combined);

		return simpleStore().search(builder.build());
	}

	/**
	 * 清空 Simple 内置语义向量数据。
	 * <p>
	 * 采用物理删除 collection 的方式，避免旧维度 schema 残留，并使在途向量写入失效。
	 * @throws IllegalStateException 集合无法打开或删除
	 */
	public void removeAll() {
		resetStore();
	}

	/**
	 * 获取默认嵌入模型。
	 * @return 默认嵌入模型，没有配置时返回 {@code null}
	 */
	@Nullable
	private static DimensionAwareEmbeddingModel getEmbeddingModel() {
		ModelProvider modelProvider = SpringUtil.getBean(ModelProvider.class);
		AiModelEntity aiModelEntity = modelProvider.resolveRuntimeModel(null, ModelTypeEnums.EMBEDDING);
		if (Objects.isNull(aiModelEntity)) {
			log.warn("没有默认的向量模型，将使用 Gitee 免费API接口，请注意安全性");
			return modelProvider.getEmbeddingModel(null);
		}
		return modelProvider.getEmbeddingModel(aiModelEntity.getName());
	}

	/**
	 * 获取 Simple 专用本地向量存储。
	 * @return Simple 专用 Zvec 存储
	 */
	private static ZvecEmbeddingStore simpleStore() {
		ZvecEmbeddingStore existing = simpleEmbeddingStore;
		if (Objects.nonNull(existing)) {
			return existing;
		}

		synchronized (STORE_LOCK) {
			if (Objects.isNull(simpleEmbeddingStore)) {
				AiKnowledgeProperties properties = SpringUtil.getBean(AiKnowledgeProperties.class);
				simpleEmbeddingStore = ZvecEmbeddingStore.builder()
					.uri(properties.getZvec().getUri())
					.metadataKeys(Set.of("type", "tempId"))
					.collectionName(SIMPLE_COLLECTION_NAME)
					.build();
			}
			return simpleEmbeddingStore;
		}
	}

	/**
	 * 关闭应用时释放本地句柄，保留磁盘集合，并使在途向量写入失效。
	 * @throws IllegalStateException 本地句柄或目录锁释放失败
	 */
	public static void closeStore() {
		synchronized (STORE_LOCK) {
			storeGeneration++;
			if (Objects.nonNull(simpleEmbeddingStore)) {
				simpleEmbeddingStore.close();
				simpleEmbeddingStore = null;
			}
		}
	}

	/**
	 * 重置 Simple 专用本地向量存储。
	 */
	private static void resetStore() {
		synchronized (STORE_LOCK) {
			storeGeneration++;
			// 内存句柄为空不代表磁盘集合不存在，启动时也必须清理旧维度索引。
			// 保留同一实例：deleteCollection 不释放句柄锁，并发检索不会拿到已关闭的 store。
			simpleStore().deleteCollection();
		}
	}

}
