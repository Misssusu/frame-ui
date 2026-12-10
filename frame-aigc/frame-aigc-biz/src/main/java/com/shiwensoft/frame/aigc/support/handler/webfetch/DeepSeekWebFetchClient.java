package com.shiwensoft.frame.aigc.support.handler.webfetch;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.support.handler.websearch.AuthorizationHeaderInjector;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.Objects;

/**
 * DeepSeek Fetch API，将单个网页转换为 Markdown 正文。
 */
public class DeepSeekWebFetchClient {

	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

	private final OkHttpClient client;

	private final String endpoint;

	/**
	 * 创建网页抓取客户端，禁用连接失败重试和重定向。
	 * @param baseUrl API 根地址或以 /v1 结尾的地址，空白时使用官方地址
	 * @param apiKey DeepSeek API Key，由调用方保证已配置
	 * @param timeout 连接、读写及整个请求的超时时间，不能为 null；零表示不设超时
	 * @throws IllegalArgumentException timeout 超出客户端支持范围时抛出
	 * @throws NullPointerException timeout 为 null 时抛出
	 */
	public DeepSeekWebFetchClient(String baseUrl, String apiKey, Duration timeout) {
		String url = StrUtil.blankToDefault(baseUrl, "https://api.deepseek.com").replaceAll("/+$", StrUtil.EMPTY);
		this.endpoint = url.endsWith("/v1") ? url + "/tools/fetch" : url + "/v1/tools/fetch";
		this.client = new OkHttpClient.Builder().callTimeout(timeout)
			.connectTimeout(timeout)
			.readTimeout(timeout)
			.writeTimeout(timeout)
			.retryOnConnectionFailure(false)
			.followRedirects(false)
			.addInterceptor(new AuthorizationHeaderInjector(apiKey))
			.build();
	}

	/**
	 * 抓取单个网页，返回 DeepSeek 提取的 Markdown 正文。
	 * @param url 非空白、最长 8192 个字符的 HTTP(S) 地址，必须含主机且不能含用户名或密码
	 * @return 非空白的 Markdown 正文，不为 null
	 * @throws IllegalArgumentException url 不符合限制或配置的请求地址、认证头无效时抛出
	 * @throws IllegalStateException HTTP 请求失败、响应无有效正文或请求及响应解析失败时抛出
	 */
	public String fetch(String url) {
		validateUrl(url);
		String payload = OBJECT_MAPPER.createObjectNode().put("url", url).toString();
		Request request = new Request.Builder().url(endpoint)
			.post(RequestBody.create(MediaType.get("application/json"), payload))
			.build();
		try (Response response = client.newCall(request).execute()) {
			if (!response.isSuccessful()) {
				String reason = switch (response.code()) {
					case 401 -> "API Key 无效";
					case 402 -> "账户余额不足";
					case 403 -> "请求被安全策略拒绝";
					case 404 -> "未获取到可用网页正文";
					case 429 -> "请求过于频繁，请稍后重试";
					case 504 -> "网页抓取超时，请稍后重试";
					default -> "服务请求失败";
				};
				throw new IllegalStateException("DeepSeek 网页抓取失败：" + reason + "（HTTP " + response.code() + "）");
			}
			JsonNode body = Objects.isNull(response.body()) ? null : OBJECT_MAPPER.readTree(response.body().string());
			if (Objects.isNull(body) || !body.path("content").isTextual()
					|| StrUtil.isBlank(body.path("content").asText())) {
				throw new IllegalStateException("DeepSeek 未返回可用网页正文");
			}
			return body.path("content").asText();
		}
		catch (IOException e) {
			throw new IllegalStateException("DeepSeek 网页抓取请求或响应解析失败，请稍后重试", e);
		}
	}

	private static void validateUrl(String url) {
		if (StrUtil.isBlank(url) || url.length() > 8192) {
			throw new IllegalArgumentException("请输入不超过 8192 个字符的 HTTP/HTTPS 网址");
		}
		try {
			URI uri = URI.create(url);
			if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
					|| StrUtil.isBlank(uri.getHost()) || Objects.nonNull(uri.getUserInfo())) {
				throw new IllegalArgumentException();
			}
		}
		catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("请输入有效的 HTTP/HTTPS 网址，且不能包含用户名或密码");
		}
	}

}
