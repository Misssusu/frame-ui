package com.shiwensoft.frame.common.neo4j.graph;

import com.shiwensoft.frame.common.neo4j.embedding.Neo4jEmbeddingStore;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.neo4j.driver.Driver;
import org.neo4j.driver.Result;
import org.neo4j.driver.Session;
import org.neo4j.driver.SessionConfig;
import org.neo4j.driver.TransactionCallback;
import org.neo4j.driver.TransactionContext;
import org.neo4j.driver.Value;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class Neo4jSummaryGraphTests {

	@Test
	@SuppressWarnings({ "unchecked", "rawtypes" })
	void shouldKeepEachSegmentsOwnParentWhenIngestingMultipleChunks() {
		Driver driver = mock(Driver.class);
		Session session = mock(Session.class);
		when(driver.session()).thenReturn(session);
		Result result = mock(Result.class);
		TransactionContext tx = mock(TransactionContext.class);
		when(driver.session(any(SessionConfig.class))).thenReturn(session);
		when(session.run(anyString(), anyMap())).thenReturn(result);
		when(session.run(anyString())).thenReturn(result);
		when(result.list()).thenReturn(List.of());
		when(tx.run(anyString(), anyMap())).thenReturn(result);
		when(session.executeWrite(any()))
			.thenAnswer(invocation -> ((TransactionCallback<?>) invocation.getArgument(0)).execute(tx));
		Neo4jEmbeddingStore store = Neo4jEmbeddingStore.builder()
			.driver(driver)
			.dimension(1)
			.label("Summary")
			.entityCreationQuery(Neo4jSummaryGraphIngestor.DEFAULT_PARENT_QUERY)
			.build();
		clearInvocations(session);
		EmbeddingModel model = mock(EmbeddingModel.class);
		when(model.embedAll(anyList()))
			.thenReturn(Response.from(List.of(Embedding.from(new float[] { 1 }), Embedding.from(new float[] { 2 }))));
		Neo4jGraphEmbeddingStoreIngestor ingestor = Neo4jSummaryGraphIngestor.builder()
			.driver(driver)
			.embeddingStore(store)
			.embeddingModel(model)
			.documentSplitter(document -> List.of(TextSegment.from("first", Metadata.from("documentId", "doc-1")),
					TextSegment.from("second", Metadata.from("documentId", "doc-1"))))
			.build();

		ingestor.ingest(Document.from("first second"));

		ArgumentCaptor<Map<String, Object>> parents = ArgumentCaptor.forClass(Map.class);
		verify(session, times(2)).run(anyString(), parents.capture());
		ArgumentCaptor<Map<String, Object>> batch = ArgumentCaptor.forClass(Map.class);
		ArgumentCaptor<String> query = ArgumentCaptor.forClass(String.class);
		verify(tx).run(query.capture(), batch.capture());
		List<String> parentIds = parents.getAllValues()
			.stream()
			.map(p -> (String) ((Map<?, ?>) p.get("metadata")).get("parentId"))
			.toList();
		assertThat(parentIds).doesNotHaveDuplicates();
		List<Map<String, Object>> rows = (List<Map<String, Object>>) batch.getValue().get("rows");
		assertThat(rows).extracting(row -> ((Value) ((Map<?, ?>) row.get("props")).get("parentId")).asString())
			.containsExactlyElementsOf(parentIds);
		assertThat(query.getValue()).contains("parentId: row.props.parentId").doesNotContain("$parentId");
		assertThat(batch.getValue()).doesNotContainKey("parentId");
	}

	@Test
	void shouldDeleteDocumentChunksIncludingOrphanParents() {
		Driver driver = mock(Driver.class);
		Session session = mock(Session.class);
		Result result = mock(Result.class);
		when(driver.session(any(SessionConfig.class))).thenReturn(session);
		when(session.run(anyString(), anyMap())).thenReturn(result);
		when(session.run(anyString())).thenReturn(result);
		when(result.list()).thenReturn(List.of());
		Neo4jEmbeddingStore store = Neo4jEmbeddingStore.builder().driver(driver).dimension(1).label("Summary").build();
		clearInvocations(session);

		TransactionContext tx = mock(TransactionContext.class);
		when(tx.run(anyString(), anyMap())).thenReturn(result);
		when(session.executeWrite(any()))
			.thenAnswer(invocation -> ((TransactionCallback<?>) invocation.getArgument(0)).execute(tx));

		store.removeByDocumentId("doc-1");

		ArgumentCaptor<String> queries = ArgumentCaptor.forClass(String.class);
		verify(session).executeWrite(any());
		verify(tx, times(2)).run(queries.capture(), eq(Map.of("documentId", "doc-1")));
		assertThat(queries.getAllValues().get(0)).contains("`Summary`");
		assertThat(queries.getAllValues().get(1)).contains("`SummaryChunk`");
		assertThat(queries.getAllValues())
			.allSatisfy(query -> assertThat(query).contains("documentId", "$documentId", "DETACH DELETE")
				.doesNotContain("HAS_SUMMARY"));
	}

}
