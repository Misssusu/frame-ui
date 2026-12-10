package com.shiwensoft.frame.aigc.config;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.config.properties.MemoryProperties;
import com.shiwensoft.frame.aigc.service.AiMem0AssistantService;
import com.shiwensoft.frame.aigc.support.evermind.EvermindMemoryClient;
import com.shiwensoft.frame.aigc.support.handler.core.RestClientLoggingInterceptor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * AI 长期记忆配置。
 *
 * @author frame
 * @date 2026/06/26
 */
@Configuration
public class AiMemoryConfiguration {

    /**
     * 创建仅供 mem0 使用的 assistant，避免复用全局 HTTP 客户端配置。
     *
     * @param aiKnowledgeProperties AI 配置
     * @return mem0 assistant
     */
    @Bean
    @ConditionalOnMissingBean
    public AiMem0AssistantService aiMem0AssistantService(AiKnowledgeProperties aiKnowledgeProperties) {
        MemoryProperties memory = aiKnowledgeProperties.getMemory();
        RestClient.Builder builder = memoryRestClientBuilder(memory, memory.getBaseUrl(), "Token ", memory.getToken(),
                false, aiKnowledgeProperties.isShowLog());
        HttpServiceProxyFactory factory = HttpServiceProxyFactory.builderFor(RestClientAdapter.create(builder.build()))
                .build();
        return factory.createClient(AiMem0AssistantService.class);
    }

    /**
     * 构建长期记忆 REST 客户端 Builder，统一 mem0 与 Evermind 的 HTTP 客户端配置。
     *
     * @param memory      全局长期记忆配置（提供连接/读取超时）
     * @param baseUrl     服务地址
     * @param authPrefix  Authorization 前缀，如 "Token " / "Bearer "
     * @param token       访问令牌，为空则不附加 Authorization
     * @param http11      是否强制 HTTP/1.1
     * @param showLog     是否挂载请求日志拦截器
     * @return RestClient.Builder
     */
    private RestClient.Builder memoryRestClientBuilder(MemoryProperties memory, String baseUrl, String authPrefix,
            String token, boolean http11, boolean showLog) {
        HttpClient.Builder httpClientBuilder = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(memory.getConnectTimeout()));
        if (http11) {
            httpClientBuilder.version(HttpClient.Version.HTTP_1_1);
        }
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClientBuilder.build());
        requestFactory.setReadTimeout(Duration.ofMillis(memory.getReadTimeout()));

        RestClient.Builder builder = RestClient.builder().requestFactory(requestFactory).baseUrl(baseUrl);
        if (StrUtil.isNotBlank(token)) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, authPrefix + token);
        }
        if (showLog) {
            builder.requestInterceptor(new RestClientLoggingInterceptor());
        }
        return builder;
    }

    /**
     * 创建仅供 Evermind 使用的长期记忆客户端。
     *
     * @param aiKnowledgeProperties AI 配置
     * @return Evermind 长期记忆客户端
     */
    @Bean
    @ConditionalOnMissingBean
    public EvermindMemoryClient evermindMemoryClient(AiKnowledgeProperties aiKnowledgeProperties) {
        MemoryProperties memory = aiKnowledgeProperties.getMemory();
        MemoryProperties.EvermindProperties evermind = memory.getEvermind();
        RestClient.Builder builder = memoryRestClientBuilder(memory, evermind.getBaseUrl(), "Bearer ",
                evermind.getToken(), true, aiKnowledgeProperties.isShowLog());
        return new EvermindMemoryClient(builder.build(), memory);
    }

}
