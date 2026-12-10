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

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import dev.langchain4j.web.search.WebSearchEngine;
import dev.langchain4j.web.search.WebSearchInformationResult;
import dev.langchain4j.web.search.WebSearchOrganicResult;
import dev.langchain4j.web.search.WebSearchRequest;
import dev.langchain4j.web.search.WebSearchResults;

import java.net.URI;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static dev.langchain4j.internal.Utils.copyIfNotNull;
import static dev.langchain4j.internal.Utils.getOrDefault;
import static dev.langchain4j.internal.ValidationUtils.ensureNotNull;

/**
 * 基于 SearXNG HTTP API 的 LangChain4j 网络搜索引擎。
 */
public class SearXNGWebSearchEngine implements WebSearchEngine {

	private final SearXNGClient client;

	private SearXNGWebSearchEngine(Builder builder) {
		ensureNotNull(builder.baseUrl, "baseUrl");
		this.client = new SearXNGClient(builder.baseUrl, getOrDefault(builder.duration, Duration.ofSeconds(10L)),
				builder.logRequests, builder.logResponses, builder.optionalParams);
	}

	/**
	 * 创建 SearXNG 搜索引擎构建器。
	 * @return 构建器
	 */
	public static Builder builder() {
		return new Builder();
	}

	private static String toCSV(List<?> values) {
		return values == null ? null : StrUtil.join(StrUtil.COMMA, values);
	}

	static URI makeURI(String urlString) {
		if (StrUtil.isBlank(urlString)) {
			throw new IllegalArgumentException("urlString can not be null or blank");
		}
		return URI.create(urlString.replaceAll("\\s+", "%20"));
	}

	private static Map<String, String> extractMetadata(SearXNGResult result) {
		Map<String, String> metadata = new HashMap<>();
		metadata.put("engine", result.getEngine());
		metadata.put("engines", toCSV(result.getEngines()));
		metadata.put("score", Double.toString(result.getScore()));
		metadata.put("category", result.getCategory());
		metadata.put("positions", toCSV(result.getPositions()));
		return metadata;
	}

	private static WebSearchOrganicResult toWebSearchOrganicResult(SearXNGResult result) {
		return WebSearchOrganicResult.from(result.getTitle(), makeURI(result.getUrl()), result.getContent(), null,
				extractMetadata(result));
	}

	private static boolean includeResult(SearXNGResult result) {
		return StrUtil.isNotBlank(result.getTitle()) && StrUtil.isNotBlank(result.getUrl())
				&& StrUtil.isNotBlank(result.getContent());
	}

	private static int maxResults(WebSearchRequest webSearchRequest) {
		return webSearchRequest.maxResults() != null ? webSearchRequest.maxResults() : Integer.MAX_VALUE;
	}

	/**
	 * 调用 SearXNG HTTP API 执行搜索，并转换为 LangChain4j 结果。
	 * <p>
	 * 会丢弃标题、链接或摘要为空的条目。{@code maxResults} 为空时不限制条数。远端未返回
	 * {@code results} 时按空列表处理。
	 * @param webSearchRequest 搜索请求，包含关键词、分页和可选的安全搜索等参数
	 * @return 结构化搜索结果，不含无效条目
	 * @throws RuntimeException 当 HTTP 请求或响应解析失败时抛出，cause 为原始异常
	 */
	@Override
	public WebSearchResults search(WebSearchRequest webSearchRequest) {
		SearXNGResponse results = client.search(webSearchRequest);
		return WebSearchResults.from(WebSearchInformationResult.from(results.getNumberOfResults()),
				CollUtil.emptyIfNull(results.getResults())
					.stream()
					.filter(SearXNGWebSearchEngine::includeResult)
					.map(SearXNGWebSearchEngine::toWebSearchOrganicResult)
					.limit(maxResults(webSearchRequest))
					.collect(Collectors.toList()));
	}

	/**
	 * SearXNG 搜索引擎构建器。
	 */
	public static class Builder {

		private String baseUrl;

		private Duration duration;

		private boolean logRequests;

		private boolean logResponses;

		private Map<String, Object> optionalParams;

		/**
		 * 设置 SearXNG 实例基础地址。
		 * @param baseUrl 基础地址，例如 {@code http://localhost:8080}
		 * @return 当前构建器
		 */
		public Builder baseUrl(String baseUrl) {
			this.baseUrl = baseUrl;
			return this;
		}

		/**
		 * 设置连接和读取超时时间。
		 * @param duration 超时时间
		 * @return 当前构建器
		 */
		public Builder duration(Duration duration) {
			this.duration = duration;
			return this;
		}

		/**
		 * 设置是否记录请求日志。
		 * @param logRequests 是否记录请求日志
		 * @return 当前构建器
		 */
		public Builder logRequests(boolean logRequests) {
			this.logRequests = logRequests;
			return this;
		}

		/**
		 * 设置是否记录响应日志。
		 * @param logResponses 是否记录响应日志
		 * @return 当前构建器
		 */
		public Builder logResponses(boolean logResponses) {
			this.logResponses = logResponses;
			return this;
		}

		/**
		 * 设置每次搜索都携带的可选参数。
		 * @param optionalParams 可选参数
		 * @return 当前构建器
		 */
		public Builder optionalParams(Map<String, Object> optionalParams) {
			this.optionalParams = copyIfNotNull(optionalParams);
			return this;
		}

		/**
		 * 创建搜索引擎。
		 * @return SearXNG 搜索引擎
		 */
		public SearXNGWebSearchEngine build() {
			return new SearXNGWebSearchEngine(this);
		}

	}

}
