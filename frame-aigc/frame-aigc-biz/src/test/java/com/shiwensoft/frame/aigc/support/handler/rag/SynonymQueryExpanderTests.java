package com.shiwensoft.frame.aigc.support.handler.rag;

import com.shiwensoft.frame.aigc.constant.DocumentTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.entity.AiTerminologyEntity;
import com.shiwensoft.frame.aigc.mapper.AiTerminologyMapper;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.RagHelper;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.filter.comparison.IsIn;
import dev.langchain4j.store.embedding.filter.logical.And;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 同义词查询扩展器单测
 */
class SynonymQueryExpanderTests {

    @Test
    void buildSearchRequestAddsStringDocumentIdsBeforeTopK() {
        AiDatasetEntity dataset = new AiDatasetEntity();
        dataset.setId(1L);
        dataset.setScore(80);
        dataset.setTopK(2);
        EmbeddingStore<TextSegment> embeddingStore = Mockito.mock(EmbeddingStore.class);

        EmbeddingSearchRequest request = RagHelper.buildSearchRequest("问题", new Embedding(new float[]{0.1F}),
                dataset, null, null, null, embeddingStore,
                DocumentVisibilityScope.restrictedIds(List.of(10L, 20L)));

        assertTrue(request.filter() instanceof And);
        And filter = (And) request.filter();
        assertTrue(filter.right() instanceof IsIn);
        IsIn documentFilter = (IsIn) filter.right();
        assertEquals(AiSliceEntity.Fields.documentId, documentFilter.key());
        assertEquals(java.util.Set.of("10", "20"), java.util.Set.copyOf(documentFilter.comparisonValues()));
        assertTrue(documentFilter.comparisonValues().stream().allMatch(String.class::isInstance));

        Metadata allowed = Metadata.from(Map.of("datasetId", "1", "type", DocumentTypeEnums.ANSWER.getType(),
                "documentId", "10"));
        Metadata denied = Metadata.from(Map.of("datasetId", "1", "type", DocumentTypeEnums.ANSWER.getType(),
                "documentId", "30"));
        assertTrue(request.filter().test(allowed));
        assertTrue(!request.filter().test(denied));
    }

    @Test
    void denyAllCannotBeSilentlyConvertedToAnUnfilteredRequest() {
        AiDatasetEntity dataset = new AiDatasetEntity();
        dataset.setId(1L);
        dataset.setScore(80);
        dataset.setTopK(2);

        assertThrows(IllegalArgumentException.class, () -> RagHelper.buildSearchRequest(
                "问题", new Embedding(new float[]{0.1F}), dataset, null, null, null,
                Mockito.mock(EmbeddingStore.class), DocumentVisibilityScope.denyAll()));
    }

    @Test
    void denyAllDiscardsPrimaryMatchesWithoutSynonymVariants() {
        DimensionAwareEmbeddingModel embeddingModel = Mockito.mock(DimensionAwareEmbeddingModel.class);
        EmbeddingStore<TextSegment> embeddingStore = Mockito.mock(EmbeddingStore.class);

        List<EmbeddingMatch<TextSegment>> result = RagHelper.mergeSynonymRecall(
                List.of(match("unauthorized", 0.9D, "受限内容")),
                List.of(new SynonymQueryExpander.ExpandedQuery("原问题", 1D)),
                embeddingModel, new AiDatasetEntity(), null, 3, embeddingStore,
                DocumentVisibilityScope.denyAll());

        assertTrue(result.isEmpty());
        verifyNoInteractions(embeddingModel, embeddingStore);
    }

    @Test
    void denyAllDiscardsPrimaryMatchesBeforeSynonymVariantSearch() {
        DimensionAwareEmbeddingModel embeddingModel = Mockito.mock(DimensionAwareEmbeddingModel.class);
        EmbeddingStore<TextSegment> embeddingStore = Mockito.mock(EmbeddingStore.class);

        List<EmbeddingMatch<TextSegment>> result = RagHelper.mergeSynonymRecall(
                List.of(match("unauthorized", 0.9D, "受限内容")),
                List.of(new SynonymQueryExpander.ExpandedQuery("原问题", 1D),
                        new SynonymQueryExpander.ExpandedQuery("同义问题", SynonymQueryExpander.SYNONYM_WEIGHT)),
                embeddingModel, new AiDatasetEntity(), null, 3, embeddingStore,
                DocumentVisibilityScope.denyAll());

        assertTrue(result.isEmpty());
        verifyNoInteractions(embeddingModel, embeddingStore);
    }

    private AiTerminologyMapper terminologyMapper;

    private SynonymQueryExpander expander;

    @BeforeEach
    void setUp() {
        terminologyMapper = Mockito.mock(AiTerminologyMapper.class);
        expander = new SynonymQueryExpander(terminologyMapper);
    }

    private AiTerminologyEntity term(Long termId, Long pid, String word) {
        AiTerminologyEntity entity = new AiTerminologyEntity();
        entity.setTermId(termId);
        entity.setPid(pid);
        entity.setWord(word);
        return entity;
    }

    private EmbeddingMatch<TextSegment> match(String embeddingId, double score, String text) {
        return new EmbeddingMatch<>(score, embeddingId, new Embedding(new float[]{0.1F}), TextSegment.from(text));
    }

    /**
     * 词典组：收款确认(标准词) + 到账/回款(同义词)
     */
    private List<AiTerminologyEntity> paymentGroup() {
        return List.of(term(1L, null, "收款确认"), term(2L, 1L, "到账"), term(3L, 1L, "回款"));
    }

    @Test
    void expandHitSynonymGeneratesGroupVariants() {
        when(terminologyMapper.selectList(any())).thenReturn(paymentGroup());

        List<SynonymQueryExpander.ExpandedQuery> result = expander.expand("回款到了怎么记账", new Long[]{1L});

        // 首项恒为原查询，权重 1.0
        assertEquals("回款到了怎么记账", result.get(0).text());
        assertEquals(1.0D, result.get(0).weight());
        // 命中"回款"，生成组内其他词的替换变体，权重 0.2
        List<String> variantTexts = result.subList(1, result.size())
                .stream()
                .map(SynonymQueryExpander.ExpandedQuery::text)
                .toList();
        assertTrue(variantTexts.contains("收款确认到了怎么记账"));
        assertTrue(variantTexts.contains("到账到了怎么记账"));
        result.subList(1, result.size()).forEach(v -> assertEquals(SynonymQueryExpander.SYNONYM_WEIGHT, v.weight()));
    }

    @Test
    void expandVariantCountCapped() {
        // 两个组均命中，可生成 4 个变体，应被截断为 3
        List<AiTerminologyEntity> dict = List.of(term(1L, null, "收款确认"), term(2L, 1L, "到账"), term(3L, 1L, "回款"),
                term(10L, null, "甲供料"), term(11L, 10L, "甲方供料"), term(12L, 10L, "业主供料"));
        when(terminologyMapper.selectList(any())).thenReturn(dict);

        List<SynonymQueryExpander.ExpandedQuery> result = expander.expand("回款后甲供料怎么入账", new Long[]{1L, 10L});

        // 原查询 + 最多 3 个变体
        assertEquals(4, result.size());
    }

    @Test
    void expandEmptyDictReturnsOriginalOnly() {
        when(terminologyMapper.selectList(any())).thenReturn(Collections.emptyList());

        List<SynonymQueryExpander.ExpandedQuery> result = expander.expand("回款到了怎么记账", new Long[]{1L});

        assertEquals(1, result.size());
        assertEquals("回款到了怎么记账", result.get(0).text());
    }

    @Test
    void expandNoSelectedTerminologySkipsExpansion() {
        // 未勾选术语组：不扩展且不查库
        List<SynonymQueryExpander.ExpandedQuery> nullResult = expander.expand("回款到了怎么记账", null);
        List<SynonymQueryExpander.ExpandedQuery> emptyResult = expander.expand("回款到了怎么记账", new Long[0]);

        assertEquals(1, nullResult.size());
        assertEquals(1, emptyResult.size());
        verify(terminologyMapper, never()).selectList(any());
    }

    @Test
    void expandNoHitReturnsOriginalOnly() {
        when(terminologyMapper.selectList(any())).thenReturn(paymentGroup());

        List<SynonymQueryExpander.ExpandedQuery> result = expander.expand("今天天气怎么样", new Long[]{1L});

        assertEquals(1, result.size());
    }

    @Test
    void expandDbErrorFallsBackToOriginal() {
        when(terminologyMapper.selectList(any())).thenThrow(new RuntimeException("db down"));

        List<SynonymQueryExpander.ExpandedQuery> result = expander.expand("回款到了怎么记账", new Long[]{1L});

        // 词典查询失败不阻断主链路，仅返回原查询
        assertEquals(1, result.size());
    }

    @Test
    void expandDbErrorReportsDegradationWithoutBreakingRecall() {
        when(terminologyMapper.selectList(any())).thenThrow(new RuntimeException("db down"));
        Map<String, String> degradation = new LinkedHashMap<>();

        List<SynonymQueryExpander.ExpandedQuery> result = expander.expand(
                "回款到了怎么记账",
                new Long[]{1L},
                (code, message) -> {
                    degradation.put("code", code);
                    degradation.put("message", message);
                }
        );

        assertEquals(1, result.size());
        assertEquals("SYNONYM_DICTIONARY_UNAVAILABLE", degradation.get("code"));
        assertEquals("同义词词典不可用，已仅使用原问题检索", degradation.get("message"));
    }

    @Test
    void mergeSynonymRecallWeightsAndDeduplicatesByBestScore() {
        AiDatasetEntity dataset = new AiDatasetEntity();
        dataset.setId(1L);
        dataset.setScore(80);
        dataset.setTopK(2);

        DimensionAwareEmbeddingModel embeddingModel = Mockito.mock(DimensionAwareEmbeddingModel.class);
        when(embeddingModel.embedAll(any())).thenReturn(Response.from(List.of(new Embedding(new float[]{0.2F}))));

        EmbeddingStore<TextSegment> embeddingStore = Mockito.mock(EmbeddingStore.class);
        EmbeddingMatch<TextSegment> primary = match("same-id", 0.8D, "主问题");
        EmbeddingMatch<TextSegment> duplicate = match("same-id", 0.7D, "同义重复");
        EmbeddingMatch<TextSegment> synonym = match("synonym-id", 0.9D, "同义命中");
        when(embeddingStore.search(any(EmbeddingSearchRequest.class)))
                .thenReturn(new EmbeddingSearchResult<>(List.of(duplicate, synonym)));

        List<SynonymQueryExpander.ExpandedQuery> expandedQueries = List.of(
                new SynonymQueryExpander.ExpandedQuery("回款", 1.0D),
                new SynonymQueryExpander.ExpandedQuery("到账", SynonymQueryExpander.SYNONYM_WEIGHT));

        List<EmbeddingMatch<TextSegment>> result = RagHelper.mergeSynonymRecall(List.of(primary), expandedQueries,
                embeddingModel, dataset, null, 2, embeddingStore);

        assertEquals(2, result.size());
        assertEquals("same-id", result.get(0).embeddingId());
        assertEquals(0.8D, result.get(0).score());
        assertEquals("synonym-id", result.get(1).embeddingId());
        assertEquals(0.18D, result.get(1).score(), 0.000001D);
    }

    @Test
    void synonymRecallReusesTheSameRestrictedDocumentScope() {
        AiDatasetEntity dataset = new AiDatasetEntity();
        dataset.setId(1L);
        dataset.setScore(80);
        dataset.setTopK(2);
        DimensionAwareEmbeddingModel embeddingModel = Mockito.mock(DimensionAwareEmbeddingModel.class);
        when(embeddingModel.embedAll(any())).thenReturn(Response.from(List.of(new Embedding(new float[]{0.2F}))));
        EmbeddingStore<TextSegment> embeddingStore = Mockito.mock(EmbeddingStore.class);
        when(embeddingStore.search(any(EmbeddingSearchRequest.class)))
                .thenReturn(new EmbeddingSearchResult<>(List.of()));
        List<SynonymQueryExpander.ExpandedQuery> expandedQueries = List.of(
                new SynonymQueryExpander.ExpandedQuery("回款", 1.0D),
                new SynonymQueryExpander.ExpandedQuery("到账", SynonymQueryExpander.SYNONYM_WEIGHT));

        RagHelper.mergeSynonymRecall(List.of(), expandedQueries, embeddingModel, dataset, null, 2,
                embeddingStore, DocumentVisibilityScope.restrictedIds(List.of(10L)));

        org.mockito.ArgumentCaptor<EmbeddingSearchRequest> requestCaptor =
                org.mockito.ArgumentCaptor.forClass(EmbeddingSearchRequest.class);
        verify(embeddingStore).search(requestCaptor.capture());
        Metadata allowed = Metadata.from(Map.of("datasetId", "1", "type", DocumentTypeEnums.ANSWER.getType(),
                "documentId", "10"));
        Metadata denied = Metadata.from(Map.of("datasetId", "1", "type", DocumentTypeEnums.ANSWER.getType(),
                "documentId", "20"));
        assertTrue(requestCaptor.getValue().filter().test(allowed));
        assertTrue(!requestCaptor.getValue().filter().test(denied));
    }

}
