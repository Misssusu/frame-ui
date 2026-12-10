package com.shiwensoft.frame.aigc.support.systemone;

import cn.hutool.core.util.StrUtil;
import cn.hutool.core.collection.CollUtil;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceContext;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceStages;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.shiwensoft.frame.aigc.support.systemone.DecisionRoutingService.RagQuestion.*;

/** 在调用线程一次评估全部已授权片段；复用现有决策封装，失败直接传播，不修改持久化元数据。 */
@Service
@RequiredArgsConstructor
public class RagDecisionService {

	private final DecisionRoutingService decisionRoutingService;

	/**
	 * 过滤结果不修改输入片段及其元数据。
	 *
	 * @param enabled 是否启用了 RAG 决策；false 时调用方保持原 RAG 行为
	 * @param matches 非 null、按原召回顺序保留的片段；允许为空
	 * @param blockWebFallback 风险剔除导致空结果时为 true，调用方不得自动转联网
	 */
	public record Result(boolean enabled, List<EmbeddingMatch<TextSegment>> matches, boolean blockWebFallback) {
	}

	/**
	 * 订阅时在当前线程同步评估全部切片，不创建线程池、不拆批、不做故障降级。
	 * @param modelRef 知识库的可选决策模型；为空时关闭
	 * @param query 原始问题，null 按空字符串处理
	 * @param matches 非 null、元素非 null 的已授权召回片段列表；调用期间不得修改
	 * @param trace 非 null 的当前请求溯源上下文，可以禁用
	 * @return 过滤结果；配置、模板、预算或模型调用异常原样通过错误信号传播
	 */
	public Mono<Result> filter(String modelRef, String query, List<EmbeddingMatch<TextSegment>> matches,
			RagTraceContext trace) {
		return Mono.<Result>fromCallable(() -> {
			// TextSegment 相等性包含正文与元数据；保持来源与原召回顺序。
			Map<TextSegment, EmbeddingMatch<TextSegment>> unique = new LinkedHashMap<>();
			matches.forEach(match -> unique.putIfAbsent(match.embedded(), match));
			List<EmbeddingMatch<TextSegment>> candidates = new ArrayList<>(unique.values());
			DecisionRoutingService.RagDecision decision = decisionRoutingService.prepareRagDecision(modelRef, query,
					candidates.stream().map(match -> match.embedded().text()).toList());
			if (decision == null) {
				trace.completed(RagTraceStages.RAG_DECISION, Map.of("enabled", false));
				return new Result(false, matches, false);
			}
			DecisionModelOptions options = decision.options();
			trace.started(RagTraceStages.RAG_DECISION, Map.of("enabled", true, "model", decision.modelId()));
			List<Map<String, Double>> scores = decision.assess();

			List<EmbeddingMatch<TextSegment>> kept = new ArrayList<>();
			List<Map<String, Object>> decisions = new ArrayList<>();
			boolean riskRemoved = false;
			for (int index = 0; index < candidates.size(); index++) {
				Verdict verdict = classify(scores.get(index), options.rag());
				EmbeddingMatch<TextSegment> candidate = candidates.get(index);
				if (verdict.keep()) {
					kept.add(candidate);
				}
				riskRemoved |= verdict.classification().equals("INJECTION");
				Map<String, Object> detail = new LinkedHashMap<>();
				detail.put("candidateId",
						candidate.embedded()
							.metadata()
							.toMap()
							.getOrDefault("sliceId",
									StrUtil.blankToDefault(candidate.embeddingId(), Integer.toString(index + 1))));
				detail.put("classification", verdict.classification());
				detail.put("scores", verdict.scores());
				decisions.add(detail);
			}
			Map<String, Object> data = new LinkedHashMap<>();
			data.put("inputCount", matches.size());
			data.put("uniqueCount", candidates.size());
			data.put("resultCount", kept.size());
			data.put("decisions", decisions);
			trace.completed(RagTraceStages.RAG_DECISION, data);
			return new Result(true, List.copyOf(kept), riskRemoved && CollUtil.isEmpty(kept));
		}).doOnError(exception -> trace.failed(RagTraceStages.RAG_DECISION, "RAG_DECISION_FAILED", "RAG 决策失败"));
	}

	private static Verdict classify(Map<String, Double> scores, DecisionModelOptions.RagOptions options) {
		if (scores.get(INJECTION.name) > options.injectionThreshold()) {
			return new Verdict(false, "INJECTION", scores);
		}
		if (scores.get(CONFLICT.name) > options.conflictThreshold()) {
			return new Verdict(true, "CONFLICTING", scores);
		}
		if (scores.get(RELEVANCE.name) < options.relevanceThreshold()) {
			return new Verdict(false, "IRRELEVANT", scores);
		}
		boolean evidence = scores.get(EVIDENCE.name) > options.evidenceThreshold();
		return new Verdict(evidence, evidence ? "EVIDENCE" : "NO_EVIDENCE", scores);
	}

	private record Verdict(boolean keep, String classification, Map<String, Double> scores) {
	}

}
