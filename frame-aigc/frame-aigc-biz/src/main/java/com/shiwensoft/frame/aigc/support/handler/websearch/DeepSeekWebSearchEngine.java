package com.shiwensoft.frame.aigc.support.handler.websearch;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.web.search.WebSearchEngine;
import dev.langchain4j.web.search.WebSearchInformationResult;
import dev.langchain4j.web.search.WebSearchOrganicResult;
import dev.langchain4j.web.search.WebSearchRequest;
import dev.langchain4j.web.search.WebSearchResults;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * DeepSeek Search API，使用搜索渠道的地址和密钥，不依赖聊天模型。
 */
public class DeepSeekWebSearchEngine implements WebSearchEngine {

	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

	private final OkHttpClient client;

	private final String endpoint;

	/**
	 * 创建独立的搜索客户端。
	 * @param baseUrl API 根地址或以 /v1 结尾的地址，空白时使用官方地址
	 * @param apiKey 搜索渠道的 DeepSeek API Key
	 * @param timeout 连接、读写及整个请求的超时时间，不能为空
	 * @throws IllegalArgumentException 超时时间无效时抛出
	 * @throws NullPointerException timeout 为 null 时抛出
	 */
	public DeepSeekWebSearchEngine(String baseUrl, String apiKey, Duration timeout) {
		String url = StrUtil.blankToDefault(baseUrl, "https://api.deepseek.com").replaceAll("/+$", StrUtil.EMPTY);
		this.endpoint = url.endsWith("/v1") ? url + "/tools/search" : url + "/v1/tools/search";
		this.client = new OkHttpClient.Builder().callTimeout(timeout)
			.connectTimeout(timeout)
			.readTimeout(timeout)
			.writeTimeout(timeout)
			.addInterceptor(new AuthorizationHeaderInjector(apiKey))
			.build();
	}

	/**
	 * 搜索网页并转换为统一结果；无命中时返回空结果集合，跳过无法解析为 HTTP(S) 地址的结果。
	 * 仅截取检索词的前 128 个 Unicode 字符，不修改调用方的原始问题。
	 * @param request 非 null 的搜索请求；条数未设置时为 10，超出范围时限制到 1～50
	 * @return 包含标题、链接、正文或摘要的搜索结果，不为 null
	 * @throws IllegalArgumentException 搜索词为空白或配置的请求地址无效时抛出
	 * @throws IllegalStateException HTTP 请求失败、响应无效或读取失败时抛出
	 */
	@Override
	public WebSearchResults search(WebSearchRequest request) {
		String query = request.searchTerms();
		if (StrUtil.isBlank(query)) {
			throw new IllegalArgumentException("DeepSeek 搜索词不能为空白");
		}
		query = query.strip();
		if (query.codePointCount(0, query.length()) > 128) {
			query = query.substring(0, query.offsetByCodePoints(0, 128));
		}
		int count = Objects.isNull(request.maxResults()) ? 10 : Math.max(1, Math.min(50, request.maxResults()));
		String payload = OBJECT_MAPPER.createObjectNode()
			.put("query", query)
			.put("count", count)
			.put("need_content", true)
			.toString();
		Request httpRequest = new Request.Builder().url(endpoint)
			.post(RequestBody.create(MediaType.get("application/json"), payload))
			.build();
		try (Response response = client.newCall(httpRequest).execute()) {
			if (!response.isSuccessful()) {
				throw new IllegalStateException("DeepSeek 搜索请求失败，HTTP " + response.code());
			}
			JsonNode body = Objects.isNull(response.body()) ? null : OBJECT_MAPPER.readTree(response.body().string());
			if (Objects.isNull(body) || !body.path("results").isArray()) {
				throw new IllegalStateException("DeepSeek 搜索响应缺少 results 数组");
			}
			List<WebSearchOrganicResult> results = new ArrayList<>();
			for (JsonNode result : body.path("results")) {
				HttpUrl url = HttpUrl.parse(result.path("url").asText());
				if (Objects.isNull(url)) {
					continue;
				}
				String summary = StrUtil.blankToDefault(result.path("summary").asText(),
						result.path("snippet").asText());
				results.add(WebSearchOrganicResult.from(result.path("title").asText(), url.uri(), summary,
						StrUtil.blankToDefault(result.path("content").asText(), summary)));
			}
			return WebSearchResults.from(WebSearchInformationResult.from((long) results.size()), results);
		}
		catch (IOException e) {
			throw new IllegalStateException("DeepSeek 搜索请求或响应解析失败", e);
		}
	}

}
