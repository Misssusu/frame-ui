package com.shiwensoft.frame.aigc.support.handler.rag.strategy.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.shiwensoft.frame.aigc.constant.DocumentTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import com.shiwensoft.frame.aigc.service.AiChatRecordService;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StandardQuestionAnswerStrategyTests {

    @Mock
    private EmbeddingStoreService embeddingStoreService;

    @Mock
    private AiChatRecordService aiChatRecordService;

    @Mock
    private EmbeddingStore<TextSegment> embeddingStore;

    private StandardQuestionAnswerStrategy strategy;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        strategy = new StandardQuestionAnswerStrategy(embeddingStoreService, aiChatRecordService);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void denyAllStillRecallsIndependentManualStandardAnswer() {
        useEmbeddingStore(embeddingStore);
        when(aiChatRecordService.listObjs(any(Wrapper.class))).thenReturn(List.of(55L));
        EmbeddingMatch<TextSegment> manualMatch = match("manual", 0.95D,
                Map.of(AiChatRecordEntity.Fields.recordId, "55",
                        AiChatRecordEntity.Fields.answerText, "人工标准答案"));
        when(embeddingStore.search(any(EmbeddingSearchRequest.class)))
                .thenReturn(new EmbeddingSearchResult<>(List.of(manualMatch)));

        List<AiMessageResultDTO> results = strategy.processChat(embedding(), dataset(), request(),
                        DocumentVisibilityScope.denyAll())
                .collectList()
                .block();

        assertThat(results).extracting(AiMessageResultDTO::getMessage).containsExactly("人工标准答案");
        ArgumentCaptor<EmbeddingSearchRequest> requestCaptor =
                ArgumentCaptor.forClass(EmbeddingSearchRequest.class);
        verify(embeddingStore).search(requestCaptor.capture());
        Metadata manualMetadata = Metadata.from(Map.of("datasetId", "10",
                "type", DocumentTypeEnums.QUESTION.getType(), "recordId", "55"));
        Metadata documentMetadata = Metadata.from(Map.of("datasetId", "10",
                "type", DocumentTypeEnums.QUESTION.getType(), "documentId", "100"));
        assertThat(requestCaptor.getValue().filter().test(manualMetadata)).isTrue();
        assertThat(requestCaptor.getValue().filter().test(documentMetadata)).isFalse();
    }

    @Test
    void denyAllWithNoManualAnswerDoesNotSearchWithoutDocumentFilter() {
        useEmbeddingStore(embeddingStore);
        when(aiChatRecordService.listObjs(any(Wrapper.class))).thenReturn(List.of());

        List<AiMessageResultDTO> results = strategy.processChat(embedding(), dataset(), request(),
                        DocumentVisibilityScope.denyAll())
                .collectList()
                .block();

        assertThat(results).isEmpty();
        verify(embeddingStore, never()).search(any());
    }

    @Test
    void usesRequestTenantSnapshotAfterContextClearedBeforeSubscription() {
        useEmbeddingStore(embeddingStore);
        when(aiChatRecordService.listObjs(any(Wrapper.class))).thenReturn(List.of());
        ChatMessageDTO request = request();
        request.setTenantId(9L);

        Flux<AiMessageResultDTO> result = strategy.processChat(embedding(), dataset(), request,
                DocumentVisibilityScope.denyAll());
        TenantContextHolder.clear();
        result.collectList().block();

        ArgumentCaptor<Wrapper<AiChatRecordEntity>> queryCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(aiChatRecordService).listObjs(queryCaptor.capture());
        QueryWrapper<AiChatRecordEntity> queryWrapper = (QueryWrapper<AiChatRecordEntity>) queryCaptor.getValue();
        queryWrapper.getSqlSegment();
        assertThat(queryWrapper.getParamNameValuePairs()).containsValue(9L);
    }

    @Test
    void restrictedScopeSearchesDocumentsAndManualAnswersSeparatelyBeforeMergingTopK() {
        useEmbeddingStore(embeddingStore);
        when(aiChatRecordService.listObjs(any(Wrapper.class))).thenReturn(List.of(55L));
        EmbeddingMatch<TextSegment> documentMatch = match("document", 0.91D,
                Map.of(AiSliceEntity.Fields.documentId, "100",
                        AiChatRecordEntity.Fields.answerText, "文档答案"));
        EmbeddingMatch<TextSegment> manualMatch = match("manual", 0.95D,
                Map.of(AiChatRecordEntity.Fields.recordId, "55",
                        AiChatRecordEntity.Fields.answerText, "人工标准答案"));
        when(embeddingStore.search(any(EmbeddingSearchRequest.class)))
                .thenReturn(new EmbeddingSearchResult<>(List.of(documentMatch)))
                .thenReturn(new EmbeddingSearchResult<>(List.of(manualMatch)));

        List<AiMessageResultDTO> results = strategy.processChat(embedding(), dataset(), request(),
                        DocumentVisibilityScope.restrictedIds(List.of(100L)))
                .collectList()
                .block();

        assertThat(results).extracting(AiMessageResultDTO::getMessage).containsExactly("人工标准答案");
        ArgumentCaptor<EmbeddingSearchRequest> requestCaptor =
                ArgumentCaptor.forClass(EmbeddingSearchRequest.class);
        verify(embeddingStore, org.mockito.Mockito.times(2)).search(requestCaptor.capture());
        Metadata allowedDocument = Metadata.from(Map.of("datasetId", "10",
                "type", DocumentTypeEnums.QUESTION.getType(), "documentId", "100"));
        Metadata deniedDocument = Metadata.from(Map.of("datasetId", "10",
                "type", DocumentTypeEnums.QUESTION.getType(), "documentId", "200"));
        Metadata manual = Metadata.from(Map.of("datasetId", "10",
                "type", DocumentTypeEnums.QUESTION.getType(), "recordId", "55"));
        assertThat(requestCaptor.getAllValues().get(0).filter().test(allowedDocument)).isTrue();
        assertThat(requestCaptor.getAllValues().get(0).filter().test(deniedDocument)).isFalse();
        assertThat(requestCaptor.getAllValues().get(1).filter().test(manual)).isTrue();
    }

    private void useEmbeddingStore(EmbeddingStore<TextSegment> store) {
        when(embeddingStoreService.embeddingStore("standard-test")).thenReturn(store);
    }

    private static AiDatasetEntity dataset() {
        AiDatasetEntity dataset = new AiDatasetEntity();
        dataset.setId(10L);
        dataset.setCollectionName("standard-test");
        dataset.setScore(80);
        dataset.setTopK(3);
        dataset.setEmptyDesc("未找到答案");
        return dataset;
    }

    private static ChatMessageDTO request() {
        ChatMessageDTO request = new ChatMessageDTO();
        request.setContent("问题");
        return request;
    }

    private static Embedding embedding() {
        return Embedding.from(new float[]{0.1F});
    }

    private static EmbeddingMatch<TextSegment> match(String id, double score, Map<String, Object> metadata) {
        return new EmbeddingMatch<>(score, id, embedding(), TextSegment.from("问题", Metadata.from(metadata)));
    }

}
