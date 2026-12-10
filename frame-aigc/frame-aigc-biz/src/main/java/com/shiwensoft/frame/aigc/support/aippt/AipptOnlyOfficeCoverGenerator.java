package com.shiwensoft.frame.aigc.support.aippt;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.config.properties.AipptOnlyOfficeProperties;
import com.shiwensoft.frame.aigc.support.exception.AipptDataException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 使用 ONLYOFFICE 转换服务生成演示文稿首屏封面。
 */
@Component
@RequiredArgsConstructor
public class AipptOnlyOfficeCoverGenerator {

	private static final int COVER_WIDTH = 960;

	private static final int COVER_HEIGHT = 540;

	private final AipptDocumentFileStore fileStore;

	private final ObjectMapper objectMapper;

	private final AipptOnlyOfficeProperties properties;

	public String generate(Long projectId, String documentKey, String documentUrl) {
		URI onlyOfficeUri = validHttpUri(properties.getUrl(), "ONLYOFFICE 服务地址无效");
		URI sourceUri = documentUri(documentUrl);
		String conversionKey = documentKey + StrUtil.DASHED
				+ UUID.randomUUID().toString().replace(StrUtil.DASHED, StrUtil.EMPTY);
		URI converterUri = URI.create(trimSlash(properties.getUrl()) + "/converter?shardkey="
				+ URLEncoder.encode(conversionKey, StandardCharsets.UTF_8));

		Map<String, Object> thumbnail = new LinkedHashMap<>();
		thumbnail.put("aspect", 1);
		thumbnail.put("first", true);
		thumbnail.put("height", COVER_HEIGHT);
		thumbnail.put("width", COVER_WIDTH);
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("async", false);
		payload.put("filetype", "pptx");
		payload.put("key", conversionKey);
		payload.put("outputtype", "jpg");
		payload.put("thumbnail", thumbnail);
		payload.put("title", "aippt-" + projectId + ".pptx");
		payload.put("url", sourceUri.toString());

		JsonNode result = convert(converterUri, payload);
		if (result.path("error").asInt() != 0 || !result.path("endConvert").asBoolean()) {
			throw new AipptDataException("ONLYOFFICE 封面转换失败");
		}
		String fileUrl = result.path("fileUrl").asText();
		if (StrUtil.isBlank(fileUrl)) throw new AipptDataException("ONLYOFFICE 封面转换结果缺少文件地址");
		URI coverUri = validHttpUri(fileUrl, "ONLYOFFICE 封面地址无效");
		if (!sameOrigin(onlyOfficeUri, coverUri)) throw new AipptDataException("ONLYOFFICE 封面地址来源不可信");

		byte[] cover = download(coverUri);
		validateJpeg(cover);
		return fileStore.uploadCover(projectId, documentKey, cover);
	}

	private JsonNode convert(URI converterUri, Map<String, Object> payload) {
		try {
			byte[] body = objectMapper.writeValueAsBytes(payload);
			HttpRequest request = HttpRequest.newBuilder(converterUri)
				.timeout(properties.getDownloadTimeout())
				.header("Content-Type", "application/json")
				.header("Accept", "application/json")
				.POST(HttpRequest.BodyPublishers.ofByteArray(body))
				.build();
			HttpResponse<byte[]> response = client().send(request, HttpResponse.BodyHandlers.ofByteArray());
			if (response.statusCode() < 200 || response.statusCode() >= 300) {
				throw new AipptDataException("ONLYOFFICE 封面转换失败");
			}
			return objectMapper.readTree(response.body());
		}
		catch (IOException exception) {
			throw new AipptDataException("ONLYOFFICE 封面转换失败", exception);
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new AipptDataException("ONLYOFFICE 封面转换被中断", exception);
		}
	}

	private byte[] download(URI coverUri) {
		HttpRequest request = HttpRequest.newBuilder(coverUri).timeout(properties.getDownloadTimeout()).GET().build();
		try {
			HttpResponse<InputStream> response = client().send(request, HttpResponse.BodyHandlers.ofInputStream());
			if (response.statusCode() < 200 || response.statusCode() >= 300) {
				throw new AipptDataException("ONLYOFFICE 封面下载失败");
			}
			try (InputStream input = response.body()) {
				return fileStore.readBounded(input);
			}
		}
		catch (IOException exception) {
			throw new AipptDataException("ONLYOFFICE 封面下载失败", exception);
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new AipptDataException("ONLYOFFICE 封面下载被中断", exception);
		}
	}

	private HttpClient client() {
		return HttpClient.newBuilder().connectTimeout(properties.getConnectTimeout()).build();
	}

	private URI documentUri(String documentUrl) {
		if (StrUtil.isBlank(documentUrl)) throw new AipptDataException("PPTX 文件地址为空");
		URI pigApiUri = validHttpUri(properties.getPigApiUrl(), "PIG API 服务地址无效");
		URI uri = URI.create(documentUrl);
		if (!uri.isAbsolute()) uri = URI.create(trimSlash(properties.getPigApiUrl()) + StrUtil.SLASH).resolve(uri);
		uri = validHttpUri(uri.toString(), "PPTX 文件地址无效");
		if (!sameOrigin(pigApiUri, uri)) throw new AipptDataException("PPTX 文件地址来源不可信");
		return uri;
	}

	private URI validHttpUri(String value, String message) {
		try {
			URI uri = URI.create(StrUtil.trim(value));
			if (!uri.isAbsolute() || (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme()))) {
				throw new IllegalArgumentException();
			}
			return uri;
		}
		catch (RuntimeException exception) {
			throw new AipptDataException(message, exception);
		}
	}

	private void validateJpeg(byte[] bytes) {
		if (bytes == null || bytes.length < 4 || (bytes[0] & 0xFF) != 0xFF || (bytes[1] & 0xFF) != 0xD8
				|| (bytes[bytes.length - 2] & 0xFF) != 0xFF || (bytes[bytes.length - 1] & 0xFF) != 0xD9) {
			throw new AipptDataException("ONLYOFFICE 封面不是有效的 JPG 文件");
		}
	}

	private boolean sameOrigin(URI expected, URI actual) {
		return Objects.equals(expected.getScheme(), actual.getScheme()) && Objects.equals(expected.getHost(), actual.getHost())
				&& effectivePort(expected) == effectivePort(actual);
	}

	private int effectivePort(URI uri) {
		return uri.getPort() >= 0 ? uri.getPort() : "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
	}

	private String trimSlash(String value) {
		return StrUtil.removeSuffix(StrUtil.trim(value), StrUtil.SLASH);
	}
}
