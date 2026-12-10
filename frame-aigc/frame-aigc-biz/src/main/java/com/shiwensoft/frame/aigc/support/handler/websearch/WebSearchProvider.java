package com.shiwensoft.frame.aigc.support.handler.websearch;

import cn.hutool.extra.spring.SpringUtil;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.WebSearchEnums;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.searxng.SearXNGWebSearchEngine;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.web.search.WebSearchEngine;
import dev.langchain4j.web.search.WebSearchRequest;
import dev.langchain4j.web.search.WebSearchResults;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 网络搜索提供者
 * <p>
 * 提供统一的网络搜索服务，通过数据库配置选择SearXNG、BoCha、Ollama或DeepSeek搜索引擎
 *
 * @author frame
 * @date 2025/2/24
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebSearchProvider {

    /**
     * 当前租户的模型配置及厂商凭据
     */
    private final AiModelService modelService;

    /**
     * AI知识库配置属性
     */
    private final AiKnowledgeProperties aiKnowledgeProperties;

    /**
     * 网络搜索引擎缓存 key: 搜索引擎名称, value: 搜索引擎实例 避免重复创建搜索引擎实例
     */
    public static Map<String, WebSearchEngine> webSearchEngineMap = new HashMap<>();

    /**
     * 执行网络搜索
     * <p>
     * 按DeepSeek、BoCha、SearXNG、Ollama顺序使用首个已启用的搜索模型
     *
     * @param query 搜索关键词
     * @return 搜索结果文本，多个结果拼接成字符串；无命中时为空字符串，无可用模型时为 null
     * @throws IllegalArgumentException 搜索关键词不符合渠道要求时抛出
     * @throws IllegalStateException    DeepSeek 请求或响应解析失败时抛出
     */
    public String search(String query) {

        AiModelEntity deepSeekModel = modelService.getByModelName(WebSearchEnums.DEEPSEEK.getName());
        if (Objects.nonNull(deepSeekModel) && YesNoEnum.YES.getCode().equals(deepSeekModel.getEnabled())) {
            WebSearchEngine webSearchEngine = new DeepSeekWebSearchEngine(deepSeekModel.getBaseUrl(),
                    deepSeekModel.getApiKey(), Duration.ofSeconds(aiKnowledgeProperties.getWebSearch().getDuration()));
            WebSearchResults searchResults = webSearchEngine.search(WebSearchRequest.builder()
                    .searchTerms(query)
                    .maxResults(aiKnowledgeProperties.getWebSearch().getMaxResults())
                    .build());
            return searchResults.toDocuments().stream().map(Document::text).collect(Collectors.joining());
        }

        AiModelEntity bochaModel = SpringUtil.getBean(ModelProvider.class)
                .getByModelName(WebSearchEnums.BOCHA.getName());

        // 处理BoCha搜索引擎
        if (Objects.nonNull(bochaModel)) {
            WebSearchEngine webSearchEngine = webSearchEngineMap.getOrDefault(WebSearchEnums.BOCHA.getName(),
                    BoChaWebSearchEngine.builder()
                            .baseUrl(bochaModel.getBaseUrl())
                            .apiKey(bochaModel.getApiKey())
                            .duration(Duration.ofSeconds(aiKnowledgeProperties.getWebSearch().getDuration()))
                            .build());

            // 缓存搜索引擎实例
            webSearchEngineMap.put(WebSearchEnums.BOCHA.getName(), webSearchEngine);

            // 执行搜索
            WebSearchResults searchResults = webSearchEngine.search(WebSearchRequest.builder()
                    .searchTerms(query)
                    .maxResults(aiKnowledgeProperties.getWebSearch().getMaxResults())
                    .build());
            // 将搜索结果转换为文本并拼接
            return searchResults.toDocuments().stream().map(Document::text).collect(Collectors.joining());
        }

        AiModelEntity xngModel = SpringUtil.getBean(ModelProvider.class)
                .getByModelName(WebSearchEnums.SEARXNG.getName());
        // 处理SearXNG搜索引擎
        if (Objects.nonNull(xngModel)) {
            WebSearchEngine webSearchEngine = webSearchEngineMap.getOrDefault(WebSearchEnums.SEARXNG.getName(),
                    SearXNGWebSearchEngine.builder()
                            .baseUrl(xngModel.getBaseUrl())
                            .duration(Duration.ofSeconds(aiKnowledgeProperties.getWebSearch().getDuration()))
                            .build());

            // 缓存搜索引擎实例
            webSearchEngineMap.put(WebSearchEnums.SEARXNG.getName(), webSearchEngine);

            // 执行搜索
            WebSearchResults searchResults = webSearchEngine.search(WebSearchRequest.builder()
                    .searchTerms(query)
                    .maxResults(aiKnowledgeProperties.getWebSearch().getMaxResults())
                    .build());

            // 将搜索结果转换为文本并拼接
            return searchResults.toDocuments().stream().map(Document::text).collect(Collectors.joining());
        }

        AiModelEntity ollamaModel = SpringUtil.getBean(ModelProvider.class)
                .getByModelName(WebSearchEnums.OLLAMA.getName());

        // 处理Ollama搜索引擎
        if (Objects.nonNull(ollamaModel)) {
            WebSearchEngine webSearchEngine = webSearchEngineMap.getOrDefault(WebSearchEnums.OLLAMA.getName(),
                    OllamaWebSearchEngine.builder()
                            .apiKey(ollamaModel.getApiKey())
                            .duration(Duration.ofSeconds(aiKnowledgeProperties.getWebSearch().getDuration()))
                            .build());

            // 缓存搜索引擎实例
            webSearchEngineMap.put(WebSearchEnums.OLLAMA.getName(), webSearchEngine);

            // 执行搜索
            WebSearchResults searchResults = webSearchEngine.search(WebSearchRequest.builder()
                    .searchTerms(query)
                    .maxResults(aiKnowledgeProperties.getWebSearch().getMaxResults())
                    .build());

            // 将搜索结果转换为文本并拼接
            return searchResults.toDocuments().stream().map(Document::text).collect(Collectors.joining());
        }

        log.error("未配置有效的网络搜索引擎，请在AI模型中配置SearXNG、BoCha、Ollama或DeepSeek搜索引擎");
        return null;
    }

}
