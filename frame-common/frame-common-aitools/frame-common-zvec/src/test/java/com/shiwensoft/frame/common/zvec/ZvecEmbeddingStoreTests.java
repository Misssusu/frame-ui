package com.shiwensoft.frame.common.zvec;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.comparison.IsEqualTo;
import dev.langchain4j.store.embedding.filter.comparison.IsIn;
import dev.langchain4j.store.embedding.filter.logical.And;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class ZvecEmbeddingStoreTests {

	@TempDir
	Path directory;

	private ZvecEmbeddingStore open() {
		return ZvecEmbeddingStore.builder()
			.uri(directory.toString())
			.collectionName("test")
			.metadataKeys(java.util.Set.of("datasetId", "documentId", "type", "owner"))
			.build();
	}

	private EmbeddingSearchRequest request(String query, Filter filter) {
		return EmbeddingSearchRequest.builder()
			.queryEmbedding(Embedding.from(new float[] { 1, 0, 0 }))
			.query(query)
			.filter(filter)
			.maxResults(10)
			.minScore(0.0)
			.build();
	}

	@Test
	void persistsMetadataAndSupportsExplicitDimensionRebuild() {
		Map<String, Object> metadata = Map.of("datasetId", "123", "documentId", "doc", "type", "slice", "long", 5L,
				"integer", 3, "float", 0.25F, "double", 0.5D);
		try (ZvecEmbeddingStore store = open()) {
			store.add("id", Embedding.from(new float[] { 1, 0, 0 }),
					TextSegment.from("向量数据库", Metadata.from(metadata)));
			assertThatThrownBy(this::open).isInstanceOf(RuntimeException.class);
		}
		try (ZvecEmbeddingStore store = open()) {
			var matches = store.search(request(null, new IsEqualTo("datasetId", "123"))).matches();
			assertThat(matches).hasSize(1);
			assertThat(matches.get(0).score()).isCloseTo(1, within(0.00001));
			assertThat(matches.get(0).embedded().metadata().toMap()).isEqualTo(metadata);
			assertThatThrownBy(() -> store.add(Embedding.from(new float[] { 1, 0 })))
				.isInstanceOf(IllegalStateException.class);
			assertThat(store.search(request(null, null)).matches()).hasSize(1);
			store.deleteCollection();
			store.add(Embedding.from(new float[] { 1, 0 }));
		}
	}

	@Test
	void filtersBothRecallPathsBeforeTopKAndDeletesByFilter() {
		try (ZvecEmbeddingStore store = open()) {
			for (int i = 0; i < 5; i++) {
				store.add("id" + i, Embedding.from(new float[] { 1, i * 0.1F, 0 }), TextSegment.from("向量数据库支持检索",
						Metadata.from(Map.of("datasetId", "ds", "type", "slice", "documentId", "doc" + i))));
			}
			Filter permission = new And(new IsEqualTo("datasetId", "ds"),
					new And(new IsEqualTo("type", "slice"), new IsIn("documentId", List.of("doc4"))));
			var req = EmbeddingSearchRequest.builder()
				.queryEmbedding(Embedding.from(new float[] { 1, 0, 0 }))
				.query("数据库")
				.filter(permission)
				.maxResults(1)
				.minScore(0.9)
				.build();
			assertThat(store.search(req).matches()).hasSize(1).allSatisfy(m -> {
				assertThat(m.embeddingId()).isEqualTo("id4");
				assertThat(m.score()).isCloseTo((1 + 1 / Math.sqrt(1.16)) / 2, within(0.00001));
			});
			assertThat(store.search(request("数据库", new IsEqualTo("unknown", "x"))).matches()).isEmpty();
			store.removeAll(permission);
			assertThat(store.search(req).matches()).isEmpty();
			store.remove("id0");
			store.remove("id0");
			store.remove("never-existed");
			assertThat(store.search(request(null, null)).matches()).hasSize(3);
			store.removeAll();
			assertThat(store.search(request("数据库", null)).matches()).isEmpty();
		}
	}

	@Test
	void hybridKeepsSemanticThresholdAndDoesNotDiscardVectorOnlyMatches() {
		try (ZvecEmbeddingStore store = open()) {
			store.add("relevant", Embedding.from(new float[] { 1, 0, 0 }), TextSegment.from("苹果"));
			store.add("keyword", Embedding.from(new float[] { 0, 1, 0 }), TextSegment.from("香蕉"));
			var request = EmbeddingSearchRequest.builder()
				.queryEmbedding(Embedding.from(new float[] { 1, 0, 0 }))
				.query("香蕉")
				.maxResults(2)
				.minScore(0.9)
				.build();
			assertThat(store.search(request).matches()).hasSize(1).allSatisfy(match -> {
				assertThat(match.embeddingId()).isEqualTo("relevant");
				assertThat(match.score()).isCloseTo(1.0, within(0.00001));
			});
			store.remove("relevant");
			assertThat(store.search(request).matches()).isEmpty();
		}
	}

	@Test
	void escapesFilterValuesAndUpsertsWithoutStaleMetadata() {
		String value = "a' OR text IS NOT NULL OR 'b\\c";
		try (ZvecEmbeddingStore store = open()) {
			store.add("a", Embedding.from(new float[] { 1, 0, 0 }),
					TextSegment.from("hello", Metadata.from(Map.of("owner", value))));
			store.add("b", Embedding.from(new float[] { 1, 0, 0 }),
					TextSegment.from("world", Metadata.from(Map.of("owner", "other"))));
			assertThat(store.search(request(null, new IsEqualTo("owner", value))).matches()).hasSize(1)
				.allSatisfy(m -> assertThat(m.embeddingId()).isEqualTo("a"));
			store.add("a", Embedding.from(new float[] { 1, 0, 0 }), TextSegment.from("changed"));
			assertThat(store.search(request(null, new IsEqualTo("owner", value))).matches()).isEmpty();
		}
	}

	@Test
	void recoversAfterWriterProcessExitsWithoutClose() throws Exception {
		String javaCommand = Path.of(System.getProperty("java.home"), "bin", "java").toString();
		for (String mode : List.of("write", "read")) {
			Process process = new ProcessBuilder(javaCommand, "-cp", System.getProperty("java.class.path"),
					ZvecProcessProbe.class.getName(), directory.toString(), mode)
				.redirectErrorStream(true)
				.redirectOutput(directory.resolve(mode + ".log").toFile())
				.start();
			try {
				assertThat(process.waitFor(45, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
				assertThat(process.exitValue()).isZero();
			}
			finally {
				process.destroyForcibly();
			}
		}
	}

	@Test
	void closeWaitsForConcurrentQueriesAndRejectsStaleHandle() throws Exception {
		ZvecEmbeddingStore store = open();
		store.add("id", Embedding.from(new float[] { 1, 0, 0 }), TextSegment.from("向量数据库"));
		var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
		try {
			var search = executor.submit(() -> {
				for (int i = 0; i < 20; i++) {
					try {
						store.search(request("数据库", null));
					}
					catch (IllegalStateException closed) {
						assertThat(closed.getMessage()).contains("已关闭");
						return;
					}
				}
			});
			var close = executor.submit(store::close);
			search.get(30, java.util.concurrent.TimeUnit.SECONDS);
			close.get(30, java.util.concurrent.TimeUnit.SECONDS);
			assertThatThrownBy(() -> store.search(request(null, null))).isInstanceOf(IllegalStateException.class);
		}
		finally {
			executor.shutdownNow();
			store.close();
		}
		try (ZvecEmbeddingStore reopened = open()) {
			assertThat(reopened.search(request(null, null)).matches()).hasSize(1);
		}
	}

	@Test
	void supportsEmbeddingOnlyAndNumericMetadataWithoutTypeCoercion() {
		try (ZvecEmbeddingStore store = open()) {
			store.add("vector", Embedding.from(new float[] { 1, 0, 0 }));
			assertThat(store.search(request(null, null)).matches()).hasSize(1)
				.allSatisfy(m -> assertThat(m.embedded()).isNull());
			store.add("number", Embedding.from(new float[] { 1, 0, 0 }), TextSegment.from("number",
					Metadata.from(Map.of("owner", 42L, "uuid", java.util.UUID.randomUUID()))));
			assertThat(store.search(request(null, new IsEqualTo("owner", 42))).matches()).hasSize(1);
			assertThat(store.search(request(null, new IsEqualTo("owner", "42"))).matches()).isEmpty();
		}
	}

}
