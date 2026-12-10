package com.shiwensoft.frame.aigc.support.provider;

import dev.langchain4j.mcp.client.McpCallContext;
import dev.langchain4j.mcp.client.transport.McpOperationHandler;
import dev.langchain4j.mcp.client.transport.McpTransport;
import dev.langchain4j.mcp.protocol.McpClientMessage;
import dev.langchain4j.mcp.protocol.McpClientMethod;
import dev.langchain4j.mcp.protocol.McpCancellationNotification;
import dev.langchain4j.mcp.protocol.McpInitializeRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

/**
 * 兼容 LangChain4j MCP 顶层 anyOf schema 转换限制。
 *
 * @author frame
 * @date 2026/06/24
 */
final class McpToolsListSchemaCompatTransport implements McpTransport {

	private static final String CANCEL_REASON = "Client disconnected";

	private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

	private final McpTransport delegate;

	private volatile boolean modernProtocol;

	private McpToolsListSchemaCompatTransport(McpTransport delegate) {
		this.delegate = delegate;
	}

	static McpTransport wrap(McpTransport delegate) {
		return new McpToolsListSchemaCompatTransport(delegate);
	}

	@Override
	public void start(McpOperationHandler messageHandler) {
		delegate.start(messageHandler);
	}

	@Override
	public CompletableFuture<String> sendInitializeRequest(McpInitializeRequest request) {
		return delegate.sendInitializeRequest(request);
	}

	@Override
	public CompletableFuture<String> sendRequest(McpClientMessage request) {
		return mapResponse(request, delegate.sendRequest(request));
	}

	@Override
	public CompletableFuture<String> sendRequest(McpCallContext context) {
		return mapResponse(context.message(), delegate.sendRequest(context));
	}

	@Override
	public void sendMessage(McpClientMessage request) {
		delegate.sendMessage(request);
	}

	@Override
	public void sendMessage(McpCallContext context) {
		delegate.sendMessage(context);
	}

	@Override
	public void checkHealth() {
		delegate.checkHealth();
	}

	@Override
	public void onFailure(Runnable actionOnFailure) {
		delegate.onFailure(actionOnFailure);
	}

	@Override
	public void setModernProtocol(boolean modernProtocol) {
		this.modernProtocol = modernProtocol;
		delegate.setModernProtocol(modernProtocol);
	}

	@Override
	public void setProtocolVersion(String protocolVersion) {
		delegate.setProtocolVersion(protocolVersion);
	}

	@Override
	public boolean requiresCancellationNotification() {
		return delegate.requiresCancellationNotification();
	}

	@Override
	public void close() throws IOException {
		delegate.close();
	}

	private CompletableFuture<String> mapResponse(McpClientMessage request, CompletableFuture<String> delegateFuture) {
		CompletableFuture<String> result = new CompletableFuture<>();
		delegateFuture.whenComplete((response, throwable) -> {
			if (throwable != null) {
				result.completeExceptionally(throwable);
				return;
			}
			try {
				result.complete(normalizeToolsListResponse(request, response));
			}
			catch (RuntimeException ex) {
				result.completeExceptionally(ex);
			}
		});
		result.whenComplete((ignored, throwable) -> {
			if (result.isCancelled()) {
				delegateFuture.cancel(true);
			}
		});

		McpChatCancellation cancellation = McpChatCancellation.current();
		if (cancellation != null) {
			cancellation.track(result, () -> sendCancellation(request));
		}
		return result;
	}

	private void sendCancellation(McpClientMessage request) {
		if (request == null || request.getId() == null) {
			return;
		}
		if (delegate.requiresCancellationNotification() || !modernProtocol) {
			delegate.sendMessage(new McpCancellationNotification(request.getId(), CANCEL_REASON));
		}
	}

	static String normalizeToolsListResponse(McpClientMessage request, String response) {
		if (request == null || request.method != McpClientMethod.TOOLS_LIST) {
			return response;
		}
		JsonNode root = JSON_MAPPER.readTree(response);
		JsonNode tools = root.path("result").path("tools");
		if (!tools.isArray()) {
			return response;
		}
		for (JsonNode tool : tools) {
			JsonNode inputSchema = tool.path("inputSchema");
			// ponytail: LangChain4j requires top-level inputSchema to stay object; drop only alternate required metadata.
			if (inputSchema instanceof ObjectNode schema && schema.has("properties")) {
				schema.remove("anyOf");
			}
		}
		return JSON_MAPPER.writeValueAsString(root);
	}

}
