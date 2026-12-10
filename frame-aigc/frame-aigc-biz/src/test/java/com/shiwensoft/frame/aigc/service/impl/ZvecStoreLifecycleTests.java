package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiEmbedStoreMapper;
import com.shiwensoft.frame.common.zvec.ZvecEmbeddingStore;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ZvecStoreLifecycleTests {

	@TempDir
	Path directory;

	@Test
	void localFallbackReopensAndExplicitResetClearsPersistedSchema() {
		AiKnowledgeProperties properties = new AiKnowledgeProperties();
		properties.getZvec().setUri(directory.toString());
		EmbeddingStoreServiceImpl service = new EmbeddingStoreServiceImpl(Map.of(), mock(AiEmbedStoreMapper.class),
				mock(AiDatasetMapper.class), properties);
		try {
			var first = service.embeddingStore("local_lifecycle");
			assertThat(first).isInstanceOf(ZvecEmbeddingStore.class);
			first.add(Embedding.from(new float[] { 1, 0, 0 }), TextSegment.from("persisted"));
			assertThat(service.embeddingStore("local_lifecycle")).isSameAs(first);
			service.evictEmbeddingStore("local_lifecycle");
			var reopened = service.embeddingStore("local_lifecycle");
			assertThat(reopened.search(
					EmbeddingSearchRequest.builder().queryEmbedding(Embedding.from(new float[] { 1, 0, 0 })).build())
				.matches()).hasSize(1);
			service.closeLocalStores();
			service = new EmbeddingStoreServiceImpl(Map.of(), mock(AiEmbedStoreMapper.class),
					mock(AiDatasetMapper.class), properties);
			// 无缓存句柄时，也必须删除磁盘 schema；不能仅移除 Map 项。
			service.deleteEmbeddingStore("local_lifecycle");
			service.embeddingStore("local_lifecycle").add(Embedding.from(new float[] { 1, 0 }));
		}
		finally {
			service.closeLocalStores();
		}
	}

}
