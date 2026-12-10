package com.shiwensoft.frame.aigc.support.handler.rag.strategy;

import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceContext;
import dev.langchain4j.data.embedding.Embedding;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UnifiedRagStrategyTests {

    @Test
    void defaultImplementationRejectsNonUnrestrictedVisibilityScope() {
        UnifiedRagStrategy strategy = new UnifiedRagStrategy() {
            @Override
            public boolean supports(String handlerType) {
                return true;
            }

            @Override
            public Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
                                                        ChatMessageDTO chatMessageDTO) {
                return Flux.empty();
            }
        };

        assertThrows(UnsupportedOperationException.class,
                () -> strategy.processChat(null, null, null,
                        DocumentVisibilityScope.restrictedIds(List.of(1L))));
        assertThrows(UnsupportedOperationException.class,
                () -> strategy.processChat(null, null, null, DocumentVisibilityScope.denyAll()));
        assertThrows(UnsupportedOperationException.class,
                () -> strategy.processChat(null, null, null, RagTraceContext.disabled(),
                        DocumentVisibilityScope.denyAll()));
    }

    @Test
    void unrestrictedVisibilityPreservesLegacyTraceOverload() {
        AtomicBoolean traced = new AtomicBoolean();
        UnifiedRagStrategy strategy = new UnifiedRagStrategy() {
            @Override
            public boolean supports(String handlerType) {
                return true;
            }

            @Override
            public Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
                                                        ChatMessageDTO chatMessageDTO, RagTraceContext traceContext) {
                traced.set(true);
                return Flux.empty();
            }
        };

        strategy.processChat(null, null, null, RagTraceContext.disabled(),
                DocumentVisibilityScope.unrestricted());

        assertTrue(traced.get());
    }

}
