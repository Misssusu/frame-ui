package com.shiwensoft.frame.aigc.support.aippt;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.config.properties.AipptOnlyOfficeProperties;
import com.shiwensoft.frame.aigc.support.exception.AipptDataException;
import com.shiwensoft.frame.aigc.support.exception.AipptStateConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 请求 ONLYOFFICE 保存当前编辑状态，并等待对应回调完成。
 */
@Component
@RequiredArgsConstructor
public class AipptOnlyOfficeForceSaveService {

	private static final int NO_CHANGES_ERROR = 4;

	private final ObjectMapper objectMapper;

	private final AipptOnlyOfficeProperties properties;

	private final ConcurrentMap<String, CompletableFuture<Void>> waiters = new ConcurrentHashMap<>();

	public Result forceSaveAndWait(String documentKey) {
		if (StrUtil.isBlank(documentKey)) throw new AipptDataException("ONLYOFFICE 文档标识为空");
		CompletableFuture<Void> waiter = new CompletableFuture<>();
		if (waiters.putIfAbsent(documentKey, waiter) != null) {
			throw new AipptStateConflictException("文档正在设置封面，请稍后再试");
		}
		try {
			int error = requestForceSave(documentKey);
			if (error == NO_CHANGES_ERROR) return Result.UNCHANGED;
			if (error != 0) throw new AipptDataException("ONLYOFFICE 强制保存失败，错误码：" + error);
			awaitCallback(waiter);
			return Result.UPDATED;
		}
		finally {
			waiters.remove(documentKey, waiter);
		}
	}

	public void complete(String documentKey) {
		if (StrUtil.isBlank(documentKey)) return;
		CompletableFuture<Void> waiter = waiters.get(documentKey);
		if (waiter != null) waiter.complete(null);
	}

	public void fail(String documentKey) {
		if (StrUtil.isBlank(documentKey)) return;
		CompletableFuture<Void> waiter = waiters.get(documentKey);
		if (waiter != null) waiter.completeExceptionally(new AipptDataException("ONLYOFFICE 强制保存回调失败"));
	}

	private int requestForceSave(String documentKey) {
		URI commandUri = URI.create(StrUtil.removeSuffix(StrUtil.trim(properties.getUrl()), StrUtil.SLASH)
				+ StrUtil.SLASH + "command");
		try {
			byte[] body = objectMapper.writeValueAsBytes(Map.of("c", "forcesave", "key", documentKey));
			HttpRequest request = HttpRequest.newBuilder(commandUri)
				.timeout(properties.getDownloadTimeout())
				.header("Content-Type", "application/json")
				.header("Accept", "application/json")
				.POST(HttpRequest.BodyPublishers.ofByteArray(body))
				.build();
			HttpResponse<byte[]> response = client().send(request, HttpResponse.BodyHandlers.ofByteArray());
			if (response.statusCode() < 200 || response.statusCode() >= 300) {
				throw new AipptDataException("ONLYOFFICE 强制保存请求失败");
			}
			JsonNode result = objectMapper.readTree(response.body());
			return result.path("error").asInt(-1);
		}
		catch (IOException exception) {
			throw new AipptDataException("ONLYOFFICE 强制保存请求失败", exception);
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new AipptDataException("ONLYOFFICE 强制保存请求被中断", exception);
		}
	}

	private void awaitCallback(CompletableFuture<Void> waiter) {
		try {
			waiter.get(properties.getDownloadTimeout().toMillis(), TimeUnit.MILLISECONDS);
		}
		catch (TimeoutException exception) {
			throw new AipptDataException("ONLYOFFICE 强制保存超时，请稍后重试", exception);
		}
		catch (ExecutionException exception) {
			if (exception.getCause() instanceof RuntimeException runtimeException) throw runtimeException;
			throw new AipptDataException("ONLYOFFICE 强制保存失败", exception);
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new AipptDataException("ONLYOFFICE 强制保存被中断", exception);
		}
	}

	private HttpClient client() {
		return HttpClient.newBuilder().connectTimeout(properties.getConnectTimeout()).build();
	}

	public enum Result {
		UPDATED, UNCHANGED
	}
}
