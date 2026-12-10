package com.shiwensoft.frame.aigc.support.handler.rag.trace;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.RagTraceCandidateDTO;
import com.shiwensoft.frame.aigc.dto.RagTraceEventDTO;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

/**
 * 单次 RAG 请求的内存溯源上下文。
 * <p>
 * 事件只进入当前 SSE，不写数据库；任何事件构建或推送异常均被吞掉，避免影响回答主链路。
 * </p>
 */
@Slf4j
public final class RagTraceContext {

    private static final int VERSION = 1;

    private final boolean enabled;

    private final String traceId;

    private final AtomicLong sequence = new AtomicLong();

    private final Map<String, Long> stageStartedAt = new ConcurrentHashMap<>();

    private final Sinks.Many<AiMessageResultDTO> eventSink = Sinks.many().multicast().onBackpressureBuffer();

    private final Object sinkLock = new Object();

    private RagTraceContext(boolean enabled, Long messageKey) {
        this.enabled = enabled;
        String requestPrefix = Objects.nonNull(messageKey) ? messageKey.toString() : "pending";
        this.traceId = StrUtil.join(StrUtil.DASHED, "rag", requestPrefix, IdUtil.fastSimpleUUID());
    }

    /**
     * 为单次 RAG 请求创建内存溯源上下文。
     *
     * @param enabled    是否启用事件记录
     * @param messageKey 当前助手消息标识；尚未生成时可为 {@code null}
     * @return 与本次请求绑定的溯源上下文
     */
    public static RagTraceContext create(boolean enabled, Long messageKey) {
        return new RagTraceContext(enabled, messageKey);
    }

    /**
     * 创建禁用状态的空溯源上下文。
     *
     * @return 不记录也不输出事件的上下文
     */
    public static RagTraceContext disabled() {
        return new RagTraceContext(false, null);
    }

    /**
     * 判断当前上下文是否记录溯源事件。
     *
     * @return 启用时返回 {@code true}
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 获取当前请求的实时溯源事件流。
     * <p>
     * 必须在业务链路开始前订阅；禁用上下文返回空流，内部推送异常被隔离。
     * </p>
     *
     * @return 只包含 {@link AiMessageResultDTO#getTraceEvent()} 的实时事件流
     */
    public Flux<AiMessageResultDTO> events() {
        if (!enabled) {
            return Flux.empty();
        }
        return eventSink.asFlux().onErrorResume(error -> {
            log.debug("RAG 溯源事件流异常，忽略该事件流: {}", error.getMessage(), error);
            return Flux.empty();
        });
    }

    /**
     * 记录阶段开始事件，不附加结构化数据。
     *
     * @param stage {@link RagTraceStages} 中定义的阶段编码
     */
    public void started(String stage) {
        started(stage, Collections.emptyMap());
    }

    /**
     * 记录阶段开始事件。
     *
     * @param stage {@link RagTraceStages} 中定义的阶段编码
     * @param data  可向当前用户展示的非敏感阶段数据；可为空 Map
     */
    public void started(String stage, Map<String, Object> data) {
        if (!enabled) {
            return;
        }
        stageStartedAt.put(stage, System.nanoTime());
        emit(stage, "STARTED", null, data, null);
    }

    /**
     * 记录阶段完成事件，不附加结构化数据。
     *
     * @param stage {@link RagTraceStages} 中定义的阶段编码
     */
    public void completed(String stage) {
        completed(stage, Collections.emptyMap());
    }

    /**
     * 记录阶段完成事件及耗时。
     *
     * @param stage {@link RagTraceStages} 中定义的阶段编码
     * @param data  可向当前用户展示的非敏感阶段结果；降级完成可包含 {@code degraded}
     */
    public void completed(String stage, Map<String, Object> data) {
        if (!enabled) {
            return;
        }
        emit(stage, "COMPLETED", elapsedMillis(stage), data, null);
    }

    /**
     * 记录阶段失败事件及耗时。
     *
     * @param stage       {@link RagTraceStages} 中定义的阶段编码
     * @param code        稳定错误码
     * @param safeMessage 不包含异常堆栈、凭据或底层响应的脱敏文案
     */
    public void failed(String stage, String code, String safeMessage) {
        if (!enabled) {
            return;
        }
        RagTraceEventDTO.ErrorInfo error = RagTraceEventDTO.ErrorInfo.builder()
                .code(code)
                .message(safeMessage)
                .build();
        emit(stage, "FAILED", elapsedMillis(stage), Collections.emptyMap(), error);
    }

    /**
     * 结束当前溯源事件流。
     * <p>
     * 可重复调用；已结束或推送失败不会影响回答主链路。
     * </p>
     */
    public void complete() {
        if (!enabled) {
            return;
        }
        synchronized (sinkLock) {
            Sinks.EmitResult result = eventSink.tryEmitComplete();
            if (result.isFailure() && result != Sinks.EmitResult.FAIL_TERMINATED) {
                log.debug("结束 RAG 溯源事件流失败，已忽略: {}", result);
            }
        }
    }

    private Long elapsedMillis(String stage) {
        Long startedAt = stageStartedAt.remove(stage);
        if (Objects.isNull(startedAt)) {
            return null;
        }
        return Math.max(0L, (System.nanoTime() - startedAt) / 1_000_000L);
    }

    private void emit(String stage, String status, Long durationMs, Map<String, Object> data,
                      RagTraceEventDTO.ErrorInfo error) {
        try {
            RagTraceEventDTO event = RagTraceEventDTO.builder()
                    .version(VERSION)
                    .traceId(traceId)
                    .sequence(sequence.incrementAndGet())
                    .stage(stage)
                    .status(status)
                    .timestamp(System.currentTimeMillis())
                    .durationMs(durationMs)
                    .data(new LinkedHashMap<>(Objects.requireNonNullElse(data, Collections.emptyMap())))
                    .error(error)
                    .build();
            AiMessageResultDTO result = new AiMessageResultDTO();
            result.setTraceEvent(event);
            synchronized (sinkLock) {
                Sinks.EmitResult emitResult = eventSink.tryEmitNext(result);
                if (emitResult.isFailure() && emitResult != Sinks.EmitResult.FAIL_TERMINATED) {
                    log.debug("推送 RAG 溯源事件失败，已忽略: {}", emitResult);
                }
            }
        }
        catch (Exception exception) {
            log.debug("推送 RAG 溯源事件失败，已忽略: {}", exception.getMessage(), exception);
        }
    }

    /**
     * 将向量检索结果转换为可展示的候选切片。
     *
     * @param matches 按召回顺序排列的向量匹配；可为 {@code null} 或空列表
     * @return 带完整正文、相似度和从 1 开始召回排名的候选列表
     */
    public static List<RagTraceCandidateDTO> candidates(List<EmbeddingMatch<TextSegment>> matches) {
        if (CollUtil.isEmpty(matches)) {
            return Collections.emptyList();
        }
        return IntStream.range(0, matches.size())
                .mapToObj(index -> toCandidate(matches.get(index), index + 1))
                .toList();
    }

    /**
     * 合并召回结果和重排结果，生成可展示的排名变化。
     *
     * @param recallMatches    按原召回顺序排列的向量匹配
     * @param rerankedSegments 按重排顺序排列的切片；未进入重排结果的候选保留空重排排名
     * @return 保持原召回顺序的候选列表，每项补充重排排名和排名变化
     */
    public static List<RagTraceCandidateDTO> rerankedCandidates(List<EmbeddingMatch<TextSegment>> recallMatches,
                                                                List<TextSegment> rerankedSegments) {
        Map<String, Integer> rerankById = new LinkedHashMap<>();
        IntStream.range(0, rerankedSegments.size()).forEach(index -> {
            String candidateId = candidateId(rerankedSegments.get(index), null);
            rerankById.putIfAbsent(candidateId, index + 1);
        });

        return IntStream.range(0, recallMatches.size()).mapToObj(index -> {
            EmbeddingMatch<TextSegment> match = recallMatches.get(index);
            RagTraceCandidateDTO candidate = toCandidate(match, index + 1);
            Integer rerankRank = rerankById.get(candidate.getCandidateId());
            candidate.setRerankRank(rerankRank);
            if (Objects.nonNull(rerankRank)) {
                candidate.setRankDelta(candidate.getRecallRank() - rerankRank);
            }
            return candidate;
        }).toList();
    }

    private static RagTraceCandidateDTO toCandidate(EmbeddingMatch<TextSegment> match, int recallRank) {
        TextSegment segment = match.embedded();
        return RagTraceCandidateDTO.builder()
                .candidateId(candidateId(segment, match.embeddingId()))
                .embeddingId(match.embeddingId())
                .documentId(metadataString(segment, AiSliceEntity.Fields.documentId))
                .sliceId(metadataString(segment, AiSliceEntity.Fields.sliceId))
                .content(segment.text())
                .score(match.score())
                .recallRank(recallRank)
                .build();
    }

    private static String candidateId(TextSegment segment, String embeddingId) {
        String sliceId = metadataString(segment, AiSliceEntity.Fields.sliceId);
        if (Objects.nonNull(sliceId)) {
            return sliceId;
        }
        return Objects.nonNull(embeddingId) ? embeddingId : Integer.toHexString(segment.text().hashCode());
    }

    private static String metadataString(TextSegment segment, String key) {
        if (Objects.isNull(segment) || Objects.isNull(segment.metadata())) {
            return null;
        }
        Object value = segment.metadata().toMap().get(key);
        return Objects.nonNull(value) ? value.toString() : null;
    }

}
