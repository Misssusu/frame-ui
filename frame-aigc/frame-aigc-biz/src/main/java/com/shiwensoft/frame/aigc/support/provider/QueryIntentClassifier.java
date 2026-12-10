package com.shiwensoft.frame.aigc.support.provider;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.config.properties.ChatToFileProperties;
import com.shiwensoft.frame.aigc.constant.QueryIntent;
import dev.langchain4j.classification.EmbeddingModelTextClassifier;
import dev.langchain4j.classification.TextClassifier;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Chat to File 意图分类器
 *
 * @author frame
 * @date 2026/04/09
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QueryIntentClassifier {

    private final AiKnowledgeProperties knowledgeProperties;

    private final ModelProvider modelProvider;

    private volatile TextClassifier<String> classifier;

    private volatile int classifierSignature;

    /**
     * 识别用户问题意图
     *
     * @param query 用户问题
     * @return 查询意图
     */
    public QueryIntent classify(String query) {
        ChatToFileProperties properties = knowledgeProperties.getChatToFile();
        if (!properties.isEnabled() || !properties.getIntentClassifier().isEnabled() || StrUtil.isBlank(query)) {
            return QueryIntent.GLOBAL_SUMMARY;
        }

        Map<String, List<String>> examplesByLabel = buildExamplesByLabel(properties);
        if (examplesByLabel.isEmpty()) {
            return QueryIntent.GLOBAL_SUMMARY;
        }

        try {
            TextClassifier<String> textClassifier = getOrCreateClassifier(examplesByLabel, properties.getIntentClassifier());
            if (textClassifier == null) {
                return QueryIntent.GLOBAL_SUMMARY;
            }
            return resolveIntent(textClassifier.classify(query));
        } catch (Exception exception) {
            log.warn("Chat to File 意图识别失败，降级为 GLOBAL_SUMMARY: {}", exception.getMessage());
            return QueryIntent.GLOBAL_SUMMARY;
        }
    }

    protected TextClassifier<String> buildClassifier(Map<String, List<String>> examplesByLabel,
                                                     ChatToFileProperties.IntentClassifierProperties properties) {
        DimensionAwareEmbeddingModel embeddingModel = modelProvider.getEmbeddingModel(null);
        if (embeddingModel == null) {
            return null;
        }

        return new EmbeddingModelTextClassifier<>(embeddingModel, examplesByLabel, properties.getTopK(),
                properties.getMinScore(), 0.5D);
    }

    private TextClassifier<String> getOrCreateClassifier(Map<String, List<String>> examplesByLabel,
                                                         ChatToFileProperties.IntentClassifierProperties properties) {
        int currentSignature = Objects.hash(examplesByLabel, properties.getTopK(), properties.getMinScore());
        if (classifier != null && classifierSignature == currentSignature) {
            return classifier;
        }

        synchronized (this) {
            if (classifier != null && classifierSignature == currentSignature) {
                return classifier;
            }
            classifier = buildClassifier(examplesByLabel, properties);
            classifierSignature = currentSignature;
            return classifier;
        }
    }

    private Map<String, List<String>> buildExamplesByLabel(ChatToFileProperties properties) {
        Map<String, List<String>> examplesByLabel = new LinkedHashMap<>(2);
        putExamples(examplesByLabel, QueryIntent.PRECISE_QA, properties.getIntentClassifier().getPreciseQaExamples());
        putExamples(examplesByLabel, QueryIntent.GLOBAL_SUMMARY,
                properties.getIntentClassifier().getGlobalSummaryExamples());
        return examplesByLabel;
    }

    private void putExamples(Map<String, List<String>> examplesByLabel, QueryIntent intent, List<String> examples) {
        if (CollUtil.isEmpty(examples)) {
            return;
        }
        List<String> filteredExamples = examples.stream().filter(StrUtil::isNotBlank).toList();
        if (CollUtil.isNotEmpty(filteredExamples)) {
            examplesByLabel.put(intent.name(), filteredExamples);
        }
    }

    private QueryIntent resolveIntent(List<String> labels) {
        if (CollUtil.isEmpty(labels)) {
            return QueryIntent.GLOBAL_SUMMARY;
        }

        for (String label : labels) {
            if (StrUtil.isBlank(label)) {
                continue;
            }
            try {
                return QueryIntent.valueOf(label);
            } catch (IllegalArgumentException ignored) {
                log.debug("忽略未知的 Chat to File 意图标签: {}", label);
            }
        }

        return QueryIntent.GLOBAL_SUMMARY;
    }

}
