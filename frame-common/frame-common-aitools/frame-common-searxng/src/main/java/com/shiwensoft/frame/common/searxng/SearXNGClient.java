/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * Adapted for PIGX: package name and project conventions changed.
 */

package com.shiwensoft.frame.common.searxng;

import cn.hutool.core.lang.Assert;
import cn.hutool.core.net.url.UrlQuery;
import cn.hutool.core.util.CharsetUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.exception.HttpException;
import dev.langchain4j.http.client.HttpClient;
import dev.langchain4j.http.client.HttpClientBuilder;
import dev.langchain4j.http.client.HttpClientBuilderLoader;
import dev.langchain4j.http.client.HttpRequest;
import dev.langchain4j.http.client.SuccessfulHttpResponse;
import dev.langchain4j.http.client.log.LoggingHttpClient;
import dev.langchain4j.web.search.WebSearchRequest;

import java.io.IOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT;
import static dev.langchain4j.http.client.HttpMethod.GET;

/**
 * SearXNG HTTP 客户端。
 */
class SearXNGClient {

	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper().enable(INDENT_OUTPUT);

	private final Map<String, Object> optionalParams;

	private final HttpClient httpClient;

	private final String baseUrl;

	SearXNGClient(String baseUrl, Duration timeout, boolean logRequests, boolean logResponses,
			Map<String, Object> optionalParams) {
		this.optionalParams = optionalParams;
		this.baseUrl = baseUrl;
		HttpClientBuilder httpClientBuilder = HttpClientBuilderLoader.loadHttpClientBuilder();
		HttpClient client = httpClientBuilder.connectTimeout(timeout).readTimeout(timeout).build();
		if (logRequests || logResponses) {
			this.httpClient = new LoggingHttpClient(client, logRequests, logResponses);
		}
		else {
			this.httpClient = client;
		}
	}

	SearXNGResponse search(WebSearchRequest request) {
		try {
			Map<String, Object> args = new HashMap<>();
			if (optionalParams != null) {
				args.putAll(optionalParams);
			}
			if (request.additionalParams() != null) {
				args.putAll(request.additionalParams());
			}
			args.put("q", request.searchTerms());
			args.put("format", "json");
			// 仅处理显式安全搜索设置，否则沿用 SearXNG 默认值。
			if (request.safeSearch() != null) {
				args.put("safesearch", request.safeSearch() ? 2 : 0);
			}
			if (request.startPage() != null) {
				args.put("pageno", request.startPage());
			}
			if (request.language() != null) {
				args.put("language", request.language());
			}
			HttpRequest httpRequest = HttpRequest.builder()
				.method(GET)
				.url(baseUrl, pathWithQuery("search", args))
				.addHeader("Content-Type", "application/json")
				.build();
			SuccessfulHttpResponse response = httpClient.execute(httpRequest);
			return OBJECT_MAPPER.readValue(response.body(), SearXNGResponse.class);
		}
		catch (IOException | HttpException ex) {
			throw new RuntimeException(ex);
		}
	}

	/**
	 * 将查询参数编码并拼接到请求路径。
	 * @param path 请求路径，例如 {@code search}
	 * @param params 查询参数，不可为 {@code null}；值为 {@code null} 的项只保留键名
	 * @return 带查询参数的请求路径；{@code params} 为空时返回原路径
	 * @throws IllegalArgumentException 当 {@code params} 为 {@code null} 时
	 */
	static String pathWithQuery(String path, Map<String, Object> params) {
		Assert.notNull(params, "params");
		String query = UrlQuery.of(params).setStrict(true).build(CharsetUtil.CHARSET_UTF_8);
		if (StrUtil.isBlank(query)) {
			return path;
		}
		return path + "?" + query;
	}

}
