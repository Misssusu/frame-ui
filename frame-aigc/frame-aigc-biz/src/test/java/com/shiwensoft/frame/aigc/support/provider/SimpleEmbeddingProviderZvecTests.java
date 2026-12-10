package com.shiwensoft.frame.aigc.support.provider;

import cn.hutool.extra.spring.SpringUtil;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.store.embedding.filter.comparison.IsEqualTo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SimpleEmbeddingProviderZvecTests {

	@TempDir
	Path directory;

	@Test
	void combinesFiltersAndPreservesDataOnSearchFailure() {
		AiKnowledgeProperties properties = new AiKnowledgeProperties();
		properties.getZvec().setUri(directory.toString());
		ModelProvider provider = mock(ModelProvider.class);
		DimensionAwareEmbeddingModel model = mock(DimensionAwareEmbeddingModel.class);
		AiModelEntity entity = new AiModelEntity();
		entity.setName("test");
		when(provider.resolveRuntimeModel(isNull(), any())).thenReturn(entity);
		when(provider.getEmbeddingModel("test")).thenReturn(model);
		when(model.embed(anyString())).thenReturn(Response.from(Embedding.from(new float[] { 1, 0, 0 })));
		try (var spring = mockStatic(SpringUtil.class, withSettings().mockMaker(org.mockito.MockMakers.INLINE))) {
			spring.when(() -> SpringUtil.getBean(AiKnowledgeProperties.class)).thenReturn(properties);
			spring.when(() -> SpringUtil.getBean(ModelProvider.class)).thenReturn(provider);
			try {
				SimpleEmbeddingProvider
					.add(TextSegment.from("向量数据库", Metadata.from(Map.of("type", "dataset", "tempId", "1"))));
				assertThat(SimpleEmbeddingProvider
					.search("数据库", 1, 0.0, new IsEqualTo("type", "other"), new IsEqualTo("tempId", "1"))
					.matches()).isEmpty();
				when(model.embed(anyString())).thenReturn(Response.from(Embedding.from(new float[] { 1, 0 })));
				assertThatThrownBy(() -> SimpleEmbeddingProvider.search("数据库", 1, 0.0))
					.isInstanceOf(IllegalStateException.class);
				when(model.embed(anyString())).thenReturn(Response.from(Embedding.from(new float[] { 1, 0, 0 })));
				assertThat(SimpleEmbeddingProvider.search("数据库", 1, 0.0).matches()).hasSize(1);
				SimpleEmbeddingProvider.removeAll();
				when(model.embed(anyString())).thenReturn(Response.from(Embedding.from(new float[] { 1, 0 })));
				SimpleEmbeddingProvider.add(TextSegment.from("new dimension"));
				assertThat(SimpleEmbeddingProvider.search("new", 1, 0.0).matches()).hasSize(1);
				// 确定性模拟旧请求的远程向量返回前，另一次初始化已经重置集合。
				doAnswer(invocation -> {
					SimpleEmbeddingProvider.removeAll();
					return Response.from(Embedding.from(new float[] { 1, 0, 0 }));
				}).when(model).embed("stale request");
				assertThatThrownBy(() -> SimpleEmbeddingProvider.add(TextSegment.from("stale request")))
					.isInstanceOf(IllegalStateException.class)
					.hasMessageContaining("请重试");
				doReturn(Response.from(Embedding.from(new float[] { 1, 0 }))).when(model).embed(anyString());
				SimpleEmbeddingProvider.add(TextSegment.from("new generation"));
				assertThat(SimpleEmbeddingProvider.search("new generation", 1, 0.0).matches()).hasSize(1);
			}
			finally {
				SimpleEmbeddingProvider.closeStore();
			}
		}
	}

}
