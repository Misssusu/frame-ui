package com.shiwensoft.frame.aigc.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.EmbedStoreSupportEnums;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiEmbedStoreEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiEmbedStoreMapper;
import com.shiwensoft.frame.aigc.support.handler.rag.EmbeddingStoreFactory;
import com.shiwensoft.frame.aigc.support.handler.rag.Neo4jEmbeddingStoreFactory;
import com.shiwensoft.frame.aigc.support.handler.rag.PgVectorEmbeddingStoreFactory;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.neo4j.embedding.Neo4jEmbeddingStore;
import com.shiwensoft.frame.common.zvec.ZvecEmbeddingStore;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.store.embedding.pgvector.PgVectorEmbeddingStore;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockMakers;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.neo4j.driver.AuthToken;
import org.neo4j.driver.Driver;
import org.neo4j.driver.GraphDatabase;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * 知识库向量存储创建链路的维度回归测试。
 *
 * @author frame
 * @date 2026/08/27
 */
@ExtendWith(MockitoExtension.class)
class EmbeddingStoreServiceImplTests {

	private static final String COLLECTION_NAME = "dataset_model_dimension_test";

	private static final String MODEL_REF = "selected_embedding_model";

	@Mock
	private AiDatasetMapper datasetMapper;

	@Mock
	private AiEmbedStoreMapper embedStoreMapper;

	@Mock
	private ModelProvider modelProvider;

	@Mock
	private DimensionAwareEmbeddingModel embeddingModel;

	@InjectMocks
	private PgVectorEmbeddingStoreFactory pgVectorFactory;

	@InjectMocks
	private Neo4jEmbeddingStoreFactory neo4jFactory;

	@BeforeAll
	static void initializeDatasetMapping() {
		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "embedding-store-tests"),
				AiDatasetEntity.class);
	}

	@AfterEach
	void tearDown() {
		EmbeddingStoreServiceImpl.EMBEDDING_STORE_MAP.remove(COLLECTION_NAME);
		Neo4jEmbeddingStoreFactory.DRIVER_MAP.remove(COLLECTION_NAME);
	}

	@Test
	void datasetWithoutStoreUsesZvecWithoutLookingUpExternalConfiguration() {
		AiDatasetEntity dataset = new AiDatasetEntity();
		dataset.setCollectionName(COLLECTION_NAME);
		when(datasetMapper.selectOne(any(), eq(false))).thenReturn(dataset);
		AiKnowledgeProperties properties = new AiKnowledgeProperties();
		EmbeddingStoreServiceImpl service = new EmbeddingStoreServiceImpl(Map.of(), embedStoreMapper, datasetMapper,
				properties);
		ZvecEmbeddingStore.Builder builder = mock(ZvecEmbeddingStore.Builder.class,
				withSettings().mockMaker(MockMakers.INLINE).defaultAnswer(RETURNS_SELF));
		ZvecEmbeddingStore expectedStore = mock(ZvecEmbeddingStore.class, withSettings().mockMaker(MockMakers.INLINE));
		when(builder.build()).thenReturn(expectedStore);
		try (MockedStatic<ZvecEmbeddingStore> stores = mockStatic(ZvecEmbeddingStore.class,
				withSettings().mockMaker(MockMakers.INLINE))) {
			stores.when(ZvecEmbeddingStore::builder).thenReturn(builder);

			assertThat(service.embeddingStore(COLLECTION_NAME)).isSameAs(expectedStore);
			assertThat(service.embeddingStore(COLLECTION_NAME)).isSameAs(expectedStore);
			verify(builder).uri(properties.getZvec().getUri());
			verify(builder).collectionName(COLLECTION_NAME);
			verify(builder).build();
			verifyNoInteractions(embedStoreMapper);
		}
	}

	@Test
	void missingExplicitStoreFailsInsteadOfFallingBackToZvec() {
		AiDatasetEntity dataset = new AiDatasetEntity();
		dataset.setCollectionName(COLLECTION_NAME);
		dataset.setStoreId(42L);
		when(datasetMapper.selectOne(any(), eq(false))).thenReturn(dataset);
		EmbeddingStoreServiceImpl service = new EmbeddingStoreServiceImpl(Map.of(), embedStoreMapper, datasetMapper,
				new AiKnowledgeProperties());
		try (MockedStatic<ZvecEmbeddingStore> stores = mockStatic(ZvecEmbeddingStore.class,
				withSettings().mockMaker(MockMakers.INLINE))) {
			assertThatThrownBy(() -> service.embeddingStore(COLLECTION_NAME)).isInstanceOf(IllegalStateException.class)
				.hasMessage("知识库指定的向量库配置不存在: 42");
			assertThat(EmbeddingStoreServiceImpl.EMBEDDING_STORE_MAP).doesNotContainKey(COLLECTION_NAME);
			stores.verifyNoInteractions();
		}
	}

	@Test
	void committedConfigurationDeletionEvictsCachedStoreWithoutDeletingVectors() throws Exception {
		AiDatasetEntity dataset = new AiDatasetEntity();
		dataset.setCollectionName(COLLECTION_NAME);
		dataset.setStoreId(42L);
		AiEmbedStoreEntity config = new AiEmbedStoreEntity();
		config.setStoreType("pgvector");
		EmbeddingStoreFactory factory = mock(EmbeddingStoreFactory.class);
		PgVectorEmbeddingStore cachedStore = mock(PgVectorEmbeddingStore.class);
		when(datasetMapper.selectOne(any(), eq(false))).thenReturn(dataset);
		when(datasetMapper.selectList(any())).thenReturn(List.of(dataset));
		when(embedStoreMapper.selectOne(any(), eq(false))).thenReturn(config, null);
		when(embedStoreMapper.deleteByIds(List.of(42L))).thenReturn(1);
		when(factory.support("pgvector")).thenReturn(true);
		when(factory.createEmbeddingStore(config, dataset)).thenReturn(cachedStore);
		EmbeddingStoreServiceImpl stores = new EmbeddingStoreServiceImpl(Map.of("pgvector", factory), embedStoreMapper,
				datasetMapper, new AiKnowledgeProperties());
		AiEmbedStoreServiceImpl configs = new AiEmbedStoreServiceImpl(stores, datasetMapper);
		ReflectionTestUtils.setField(configs, "baseMapper", embedStoreMapper);
		assertThat(stores.embeddingStore(COLLECTION_NAME)).isSameAs(cachedStore);

		TransactionSynchronizationManager.initSynchronization();
		try {
			assertThat(configs.removeBatchByIds(List.of(42L))).isTrue();
			// 数据库提交前仍保留旧实例，避免回滚时误失效。
			assertThat(stores.embeddingStore(COLLECTION_NAME)).isSameAs(cachedStore);
			TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
			assertThatThrownBy(() -> stores.embeddingStore(COLLECTION_NAME)).isInstanceOf(IllegalStateException.class)
				.hasMessage("知识库指定的向量库配置不存在: 42");
			verifyNoInteractions(cachedStore);
		}
		finally {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	void localDatasetDeletionCleansCollectionOnlyAfterCommit() {
		AiDatasetEntity dataset = new AiDatasetEntity();
		dataset.setId(42L);
		dataset.setCollectionName("frame_42");
		when(datasetMapper.selectList(any())).thenReturn(List.of(dataset));
		when(datasetMapper.deleteByIds(List.of(42L))).thenReturn(1);
		var stores = mock(com.shiwensoft.frame.aigc.service.EmbeddingStoreService.class);
		AiDatasetServiceImpl datasets = new AiDatasetServiceImpl(null, null, null, null, stores);
		ReflectionTestUtils.setField(datasets, "baseMapper", datasetMapper);
		TransactionSynchronizationManager.initSynchronization();
		try {
			assertThat(datasets.removeBatchByIds(List.of(42L))).isTrue();
			verifyNoInteractions(stores);
			TransactionSynchronizationManager.getSynchronizations()
				.forEach(callback -> callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
			verifyNoInteractions(stores);
			TransactionSynchronizationManager.getSynchronizations().forEach(callback -> callback.afterCommit());
			verify(stores).deleteEmbeddingStore("frame_42");
		}
		finally {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	void rolledBackConfigurationDeletionKeepsCachedStore() {
		AiDatasetEntity dataset = new AiDatasetEntity();
		dataset.setCollectionName(COLLECTION_NAME);
		when(datasetMapper.selectList(any())).thenReturn(List.of(dataset));
		when(embedStoreMapper.deleteByIds(List.of(42L))).thenReturn(1);
		PgVectorEmbeddingStore cachedStore = mock(PgVectorEmbeddingStore.class);
		EmbeddingStoreServiceImpl.EMBEDDING_STORE_MAP.put(COLLECTION_NAME, cachedStore);
		EmbeddingStoreServiceImpl stores = new EmbeddingStoreServiceImpl(Map.of(), embedStoreMapper, datasetMapper,
				new AiKnowledgeProperties());
		AiEmbedStoreServiceImpl configs = new AiEmbedStoreServiceImpl(stores, datasetMapper);
		ReflectionTestUtils.setField(configs, "baseMapper", embedStoreMapper);

		TransactionSynchronizationManager.initSynchronization();
		try {
			assertThat(configs.removeBatchByIds(List.of(42L))).isTrue();
			TransactionSynchronizationManager.getSynchronizations()
				.forEach(callback -> callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
			assertThat(stores.embeddingStore(COLLECTION_NAME)).isSameAs(cachedStore);
			verifyNoInteractions(cachedStore);
		}
		finally {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	void blockedCollectionDoesNotBlockAnotherCollection() throws Exception {
		EmbeddingStoreFactory factory = mock(EmbeddingStoreFactory.class);
		AiEmbedStoreEntity config = new AiEmbedStoreEntity();
		config.setStoreType("pgvector");
		AiModelEntity model = new AiModelEntity();
		model.setDimensions(3);
		EmbeddingStoreServiceImpl service = new EmbeddingStoreServiceImpl(Map.of("pgvector", factory), embedStoreMapper,
				datasetMapper, new AiKnowledgeProperties());
		PgVectorEmbeddingStore store = mock(PgVectorEmbeddingStore.class);
		CountDownLatch entered = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		when(factory.support("pgvector")).thenReturn(true);
		when(factory.createEmbeddingStore(config, COLLECTION_NAME, 3)).thenAnswer(invocation -> {
			entered.countDown();
			if (!release.await(5, TimeUnit.SECONDS)) {
				throw new IllegalStateException("test initialization timed out");
			}
			return store;
		});
		when(factory.createEmbeddingStore(config, COLLECTION_NAME + "_other", 3)).thenReturn(store);
		ExecutorService executor = Executors.newFixedThreadPool(3);
		try {
			var first = executor.submit(() -> service.embeddingStore(COLLECTION_NAME, config, model));
			assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();
			var same = executor.submit(() -> service.embeddingStore(COLLECTION_NAME, config, model));
			var other = executor.submit(() -> service.embeddingStore(COLLECTION_NAME + "_other", config, model));
			assertThat(other.get(2, TimeUnit.SECONDS)).isSameAs(store);
			release.countDown();
			assertThat(first.get(2, TimeUnit.SECONDS)).isSameAs(store);
			assertThat(same.get(2, TimeUnit.SECONDS)).isSameAs(store);
			verify(factory).createEmbeddingStore(config, COLLECTION_NAME, 3);
		}
		finally {
			release.countDown();
			executor.shutdownNow();
			executor.awaitTermination(5, TimeUnit.SECONDS);
			EmbeddingStoreServiceImpl.EMBEDDING_STORE_MAP.remove(COLLECTION_NAME + "_other");
		}
	}

	@ParameterizedTest
	@MethodSource("dimensionScenarios")
	void pgVectorUsesSelectedModelDimensionInsteadOfStoreConfiguration(String extData, int modelDimension) {
		EmbeddingStoreServiceImpl service = service(pgVectorFactory, EmbedStoreSupportEnums.PGVECTOR, extData,
				modelDimension);
		PgVectorEmbeddingStore.PgVectorEmbeddingStoreBuilder builder = mock(
				PgVectorEmbeddingStore.PgVectorEmbeddingStoreBuilder.class, RETURNS_SELF);
		PgVectorEmbeddingStore expectedStore = mock(PgVectorEmbeddingStore.class);
		when(builder.build()).thenReturn(expectedStore);
		try (MockedStatic<PgVectorEmbeddingStore> stores = mockStatic(PgVectorEmbeddingStore.class,
				withSettings().mockMaker(MockMakers.INLINE))) {
			stores.when(PgVectorEmbeddingStore::builder).thenReturn(builder);

			assertThat(service.embeddingStore(COLLECTION_NAME)).isSameAs(expectedStore);

			ArgumentCaptor<Integer> dimension = ArgumentCaptor.forClass(Integer.class);
			verify(builder).dimension(dimension.capture());
			assertThat(dimension.getValue()).isEqualTo(modelDimension);
			verify(builder).table(COLLECTION_NAME);
			verify(builder).dropTableFirst(false);
		}
	}

	@ParameterizedTest
	@MethodSource("dimensionScenarios")
	void neo4jUsesSelectedModelDimensionInsteadOfStoreConfiguration(String extData, int modelDimension) {
		EmbeddingStoreServiceImpl service = service(neo4jFactory, EmbedStoreSupportEnums.NEO4J, extData,
				modelDimension);
		Neo4jEmbeddingStore.Builder builder = mock(Neo4jEmbeddingStore.Builder.class, RETURNS_SELF);
		Neo4jEmbeddingStore expectedStore = mock(Neo4jEmbeddingStore.class);
		Driver driver = mock(Driver.class);
		when(builder.build()).thenReturn(expectedStore);
		try (MockedStatic<Neo4jEmbeddingStore> stores = mockStatic(Neo4jEmbeddingStore.class,
				withSettings().mockMaker(MockMakers.INLINE));
				MockedStatic<GraphDatabase> drivers = mockStatic(GraphDatabase.class,
						withSettings().mockMaker(MockMakers.INLINE))) {
			stores.when(Neo4jEmbeddingStore::builder).thenReturn(builder);
			drivers.when(() -> GraphDatabase.driver(anyString(), any(AuthToken.class))).thenReturn(driver);

			assertThat(service.embeddingStore(COLLECTION_NAME)).isSameAs(expectedStore);

			ArgumentCaptor<Integer> dimension = ArgumentCaptor.forClass(Integer.class);
			verify(builder).dimension(dimension.capture());
			assertThat(dimension.getValue()).isEqualTo(modelDimension);
			verify(builder).indexName(COLLECTION_NAME);
		}
	}

	private EmbeddingStoreServiceImpl service(EmbeddingStoreFactory factory, EmbedStoreSupportEnums storeType,
			String extData, int modelDimension) {
		AiDatasetEntity dataset = new AiDatasetEntity();
		dataset.setCollectionName(COLLECTION_NAME);
		dataset.setEmbeddingModel(MODEL_REF);
		dataset.setStoreId(1L);
		AiEmbedStoreEntity store = new AiEmbedStoreEntity();
		store.setStoreType(storeType.getType());
		store.setUri("bolt://localhost:7687");
		store.setExtData(extData);
		when(datasetMapper.selectOne(any(), eq(false))).thenReturn(dataset);
		when(embedStoreMapper.selectOne(any(), eq(false))).thenReturn(store);
		when(modelProvider.getEmbeddingModel(MODEL_REF)).thenReturn(embeddingModel);
		when(embeddingModel.dimension()).thenReturn(modelDimension);
		return new EmbeddingStoreServiceImpl(Map.of(storeType.getType(), factory), embedStoreMapper, datasetMapper,
				new AiKnowledgeProperties());
	}

	private static Stream<Arguments> dimensionScenarios() {
		return Stream.of(Arguments.of("{\"dimension\":1024}", 2560), Arguments.of("{\"dimension\":768}", 2560),
				Arguments.of("{\"dimension\":1024}", 1536), Arguments.of("{}", 2560), Arguments.of(null, 2560));
	}

}
