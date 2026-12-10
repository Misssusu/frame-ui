package com.shiwensoft.frame.common.zvec;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.filter.comparison.IsEqualTo;

import java.util.Set;

/** 独立 JVM 持久化及跨平台原生库探针；仅使用调用者提供的临时目录。 */
public final class ZvecProcessProbe {

	public static void main(String[] args) {
		try (ZvecEmbeddingStore store = ZvecEmbeddingStore.builder()
			.uri(args[0])
			.collectionName("probe")
			.metadataKeys(Set.of("owner"))
			.build()) {
			Embedding embedding = Embedding.from(new float[] { 1, 0, 0 });
			if ("write".equals(args[1])) {
				store.add("persisted", embedding, TextSegment.from("向量数据库", Metadata.from("owner", "allowed")));
				// 模拟进程未执行 close 即退出。验证不显式 flush 时 WAL 仍能恢复已确认写入。
				Runtime.getRuntime().halt(0);
			}
			var matches = store
				.search(EmbeddingSearchRequest.builder()
					.queryEmbedding(embedding)
					.query("数据库")
					.filter(new IsEqualTo("owner", "allowed"))
					.maxResults(1)
					.minScore(0.9)
					.build())
				.matches();
			if (matches.size() != 1 || !"persisted".equals(matches.get(0).embeddingId())) {
				throw new AssertionError("跨进程中文混合检索恢复失败: " + matches);
			}
			System.out
				.println("ZVEC_RECOVERY_OK " + System.getProperty("os.name") + "/" + System.getProperty("os.arch"));
		}
	}

}
