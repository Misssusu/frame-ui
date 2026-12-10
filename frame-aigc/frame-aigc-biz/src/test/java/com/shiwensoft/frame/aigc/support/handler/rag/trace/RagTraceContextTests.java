package com.shiwensoft.frame.aigc.support.handler.rag.trace;

import com.shiwensoft.frame.aigc.dto.RagTraceCandidateDTO;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RagTraceContextTests {

    @Test
    void rerankedCandidatesUseSliceIdentityWhenContentsAreIdentical() {
        TextSegment first = TextSegment.from("相同正文",
                Metadata.from(Map.of(AiSliceEntity.Fields.sliceId, "slice-1")));
        TextSegment second = TextSegment.from("相同正文",
                Metadata.from(Map.of(AiSliceEntity.Fields.sliceId, "slice-2")));
        Embedding embedding = Embedding.from(new float[] { 0.1F, 0.2F });
        List<EmbeddingMatch<TextSegment>> recallMatches = List.of(
                new EmbeddingMatch<>(0.91D, "embedding-1", embedding, first),
                new EmbeddingMatch<>(0.89D, "embedding-2", embedding, second)
        );

        List<RagTraceCandidateDTO> candidates = RagTraceContext.rerankedCandidates(
                recallMatches,
                List.of(second, first)
        );

        assertThat(candidates).extracting(
                RagTraceCandidateDTO::getCandidateId,
                RagTraceCandidateDTO::getRecallRank,
                RagTraceCandidateDTO::getRerankRank,
                RagTraceCandidateDTO::getRankDelta
        ).containsExactly(
                org.assertj.core.groups.Tuple.tuple("slice-1", 1, 2, -1),
                org.assertj.core.groups.Tuple.tuple("slice-2", 2, 1, 1)
        );
    }

}
