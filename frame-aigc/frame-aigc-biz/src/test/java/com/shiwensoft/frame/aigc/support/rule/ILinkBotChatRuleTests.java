package com.shiwensoft.frame.aigc.support.rule;

import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.support.handler.rag.RagDocumentVisibilityResolver;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.UnifiedRagStrategy;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.output.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ILinkBotChatRule} 单元测试。
 *
 * @author frame
 * @date 2026/06/17
 */
@ExtendWith(MockitoExtension.class)
class ILinkBotChatRuleTests {

    @Mock
    private AiDatasetService aiDatasetService;

    @Mock
    private ModelProvider modelProvider;

    @Mock
    private RagDocumentVisibilityResolver visibilityResolver;

    @Mock
    private UnifiedRagStrategy standardQuestionAnswerStrategy;

    @Mock
    private UnifiedRagStrategy vectorRetrievalAugmentedGenerationStrategy;

    @Mock
    private DimensionAwareEmbeddingModel embeddingModel;

    private ILinkBotChatRule rule;

    private final DocumentVisibilityScope visibilityScope =
            DocumentVisibilityScope.restrictedIds(List.of(100L));

    @BeforeEach
    void setUp() {
        rule = new ILinkBotChatRule(aiDatasetService, modelProvider, visibilityResolver, standardQuestionAnswerStrategy,
                vectorRetrievalAugmentedGenerationStrategy);
        org.mockito.Mockito.lenient().when(visibilityResolver.resolve(any()))
                .thenReturn(visibilityScope);
        org.mockito.Mockito.lenient().when(visibilityResolver.resolve(any(), any()))
                .thenReturn(visibilityScope);
    }

    @Test
    void processDisablesSimilarQuestionsForRuntimeDataset() {
        ChatMessageDTO chatMessageDTO = new ChatMessageDTO();
        chatMessageDTO.setDatasetId(10L);
        chatMessageDTO.setContent("你好");
        ChatMessageDTO.ExtDetails extDetails = new ChatMessageDTO.ExtDetails();
        extDetails.setRoleIds(List.of(20L, 30L));
        chatMessageDTO.setExtDetails(extDetails);

        AiDatasetEntity dataset = dataset(YesNoEnum.NO.getCode());
        Embedding queryEmbedding = Embedding.from(new float[] { 0.1F, 0.2F });
        when(aiDatasetService.getById(10L)).thenReturn(dataset);
        when(modelProvider.getEmbeddingModel("embedding-model")).thenReturn(embeddingModel);
        when(embeddingModel.embed("你好")).thenReturn(Response.from(queryEmbedding));
        when(vectorRetrievalAugmentedGenerationStrategy.processChat(eq(queryEmbedding), any(AiDatasetEntity.class),
                eq(chatMessageDTO), eq(visibilityScope))).thenReturn(Flux.just(new AiMessageResultDTO("answer")));

        List<AiMessageResultDTO> results = rule.process(chatMessageDTO).collectList().block();

        assertThat(results).extracting(AiMessageResultDTO::getMessage).containsExactly("answer");
        assertThat(dataset.getSimilarQuestionFlag()).isEqualTo(YesNoEnum.YES.getCode());

        ArgumentCaptor<AiDatasetEntity> datasetCaptor = ArgumentCaptor.forClass(AiDatasetEntity.class);
        verify(vectorRetrievalAugmentedGenerationStrategy).processChat(eq(queryEmbedding), datasetCaptor.capture(),
                eq(chatMessageDTO), eq(visibilityScope));
        assertThat(datasetCaptor.getValue()).isNotSameAs(dataset);
        assertThat(datasetCaptor.getValue().getSimilarQuestionFlag()).isEqualTo(YesNoEnum.NO.getCode());
        verify(visibilityResolver).resolve(10L, List.of(20L, 30L));
        verifyNoInteractions(standardQuestionAnswerStrategy);
    }

    @Test
    void processDoesNotInvokeVectorStrategyWhenStandardAnswerExists() {
        ChatMessageDTO chatMessageDTO = new ChatMessageDTO();
        chatMessageDTO.setDatasetId(10L);
        chatMessageDTO.setContent("你好");

        AiDatasetEntity dataset = dataset(YesNoEnum.YES.getCode());
        Embedding queryEmbedding = Embedding.from(new float[] { 0.1F, 0.2F });
        when(aiDatasetService.getById(10L)).thenReturn(dataset);
        when(modelProvider.getEmbeddingModel("embedding-model")).thenReturn(embeddingModel);
        when(embeddingModel.embed("你好")).thenReturn(Response.from(queryEmbedding));
        when(standardQuestionAnswerStrategy.processChat(eq(queryEmbedding), any(AiDatasetEntity.class),
                eq(chatMessageDTO), eq(visibilityScope))).thenReturn(Flux.just(new AiMessageResultDTO("标准答案")));

        List<AiMessageResultDTO> results = rule.process(chatMessageDTO).collectList().block();

        assertThat(results).extracting(AiMessageResultDTO::getMessage).containsExactly("标准答案");
        verify(visibilityResolver).resolve(10L);
        verifyNoInteractions(vectorRetrievalAugmentedGenerationStrategy);
    }

    private AiDatasetEntity dataset(String standardFlag) {
        AiDatasetEntity dataset = new AiDatasetEntity();
        dataset.setId(10L);
        dataset.setEmbeddingModel("embedding-model");
        dataset.setSimilarQuestionFlag(YesNoEnum.YES.getCode());
        dataset.setStandardFlag(standardFlag);
        return dataset;
    }

}
