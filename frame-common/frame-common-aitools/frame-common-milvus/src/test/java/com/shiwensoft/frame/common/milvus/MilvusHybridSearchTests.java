package com.shiwensoft.frame.common.milvus;

import dev.langchain4j.data.embedding.Embedding;
import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.service.collection.request.HasCollectionReq;
import io.milvus.v2.service.vector.request.HybridSearchReq;
import io.milvus.v2.service.vector.request.ranker.RRFRanker;
import io.milvus.v2.service.vector.response.SearchResp;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MilvusHybridSearchTests {

	@Test
	void shouldKeepRrfNormalizationAndBm25HybridRequestWithNewSdk() {
		MilvusClientV2 client = mock(MilvusClientV2.class);
		when(client.hasCollection(any(HasCollectionReq.class))).thenReturn(true);
		when(client.hybridSearch(any(HybridSearchReq.class))).thenReturn(SearchResp.builder()
			.searchResults(List.of(List.of(SearchResp.SearchResult.builder()
				.id("slice-1")
				.score(2.0f / 61)
				.entity(Map.of("text", "Milvus RAG"))
				.build())))
			.build());

		MilvusEmbeddingStore store = new MilvusEmbeddingStore(client, "rag", 2, null, null, null, null, null, null,
				false, false, "id", "text", "metadata", "vector", "sparse_vector",
				MilvusEmbeddingStore.MilvusSparseMode.BM25);
		var result = store.search(MilvusEmbeddingSearchRequest.milvusBuilder()
			.queryEmbedding(Embedding.from(new float[] { 1, 0 }))
			.sparseQueryText("Milvus RAG")
			.searchMode(MilvusEmbeddingSearchMode.HYBRID)
			.maxResults(5)
			.minScore(0.9)
			.build());

		assertThat(result.matches()).hasSize(1);
		assertThat(result.matches().get(0).score()).isCloseTo(1.0, within(0.000001));
		ArgumentCaptor<HybridSearchReq> request = ArgumentCaptor.forClass(HybridSearchReq.class);
		verify(client).hybridSearch(request.capture());
		assertThat(request.getValue().getSearchRequests()).hasSize(2);
		assertThat(request.getValue().getRanker()).isInstanceOf(RRFRanker.class);
		assertThat(request.getValue().getRanker().getParams()).containsEntry("strategy", "rrf");
	}

}
