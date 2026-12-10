package com.shiwensoft.frame.aigc.support.handler.rag.strategy.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.constant.DocumentTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallDTO;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallRequestDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import com.shiwensoft.frame.aigc.support.handler.rag.RagDocumentVisibilityResolver;
import com.shiwensoft.frame.aigc.support.handler.rag.SynonymQueryExpander;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StandardRetrievalStrategyTests {

    @Mock
    private ModelProvider modelProvider;

    @Mock
    private SynonymQueryExpander synonymQueryExpander;

    @Mock
    private AiDocumentMapper aiDocumentMapper;

    @Mock
    private RagDocumentVisibilityResolver visibilityResolver;

    @Mock
    private DimensionAwareEmbeddingModel embeddingModel;

    @Mock
    private EmbeddingStore<TextSegment> embeddingStore;

    private StandardRetrievalStrategy strategy;

    @BeforeEach
    void setUp() {
        strategy = new StandardRetrievalStrategy(modelProvider, synonymQueryExpander, aiDocumentMapper,
                visibilityResolver);
    }

    @Test
    void denyAllReturnsEmptyBeforeEmbeddingOrVectorSearch() {
        AiSliceReCallRequestDTO request = request();
        request.setRoleIds(List.of(20L, 30L));
        when(visibilityResolver.resolve(10L, List.of(20L, 30L))).thenReturn(DocumentVisibilityScope.denyAll());

        List<AiSliceReCallDTO> results = strategy.performRetrieval(request, dataset(), embeddingStore);

        assertThat(results).isEmpty();
        verify(visibilityResolver).resolve(10L, List.of(20L, 30L));
        verifyNoInteractions(modelProvider, synonymQueryExpander, aiDocumentMapper, embeddingStore);
    }

    @Test
    void roleSnapshotIsNotAcceptedOrExposedByJson() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        AiSliceReCallRequestDTO request = request();
        request.setRoleIds(List.of(20L));

        assertThat(objectMapper.writeValueAsString(request)).doesNotContain("roleIds");
        assertThat(objectMapper.readValue("{\"roleIds\":[30]}", AiSliceReCallRequestDTO.class).getRoleIds()).isNull();
    }

    @Test
    void recallUsesResolvedDocumentIdsInTheVectorFilter() {
        DocumentVisibilityScope scope = DocumentVisibilityScope.restrictedIds(List.of(100L));
        when(visibilityResolver.resolve(10L)).thenReturn(scope);
        when(modelProvider.getEmbeddingModel("embedding-model")).thenReturn(embeddingModel);
        when(embeddingModel.embed("问题")).thenReturn(Response.from(Embedding.from(new float[]{0.1F})));
        when(synonymQueryExpander.expand("问题", null))
                .thenReturn(List.of(new SynonymQueryExpander.ExpandedQuery("问题", 1.0D)));
        when(embeddingStore.search(any(EmbeddingSearchRequest.class)))
                .thenReturn(new EmbeddingSearchResult<>(List.of()));

        List<AiSliceReCallDTO> results = strategy.performRetrieval(request(), dataset(), embeddingStore);

        assertThat(results).isEmpty();
        ArgumentCaptor<EmbeddingSearchRequest> requestCaptor =
                ArgumentCaptor.forClass(EmbeddingSearchRequest.class);
        verify(embeddingStore).search(requestCaptor.capture());
        Metadata allowed = Metadata.from(Map.of("datasetId", "10", "type", DocumentTypeEnums.ANSWER.getType(),
                "documentId", "100"));
        Metadata denied = Metadata.from(Map.of("datasetId", "10", "type", DocumentTypeEnums.ANSWER.getType(),
                "documentId", "200"));
        assertThat(requestCaptor.getValue().filter().test(allowed)).isTrue();
        assertThat(requestCaptor.getValue().filter().test(denied)).isFalse();
    }

    private static AiDatasetEntity dataset() {
        AiDatasetEntity dataset = new AiDatasetEntity();
        dataset.setId(10L);
        dataset.setEmbeddingModel("embedding-model");
        dataset.setScore(80);
        dataset.setTopK(3);
        return dataset;
    }

    private static AiSliceReCallRequestDTO request() {
        AiSliceReCallRequestDTO request = new AiSliceReCallRequestDTO();
        request.setContent("问题");
        request.setTopK(3);
        request.setReRanking("0");
        return request;
    }

}
