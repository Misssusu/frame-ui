package com.shiwensoft.frame.aigc.support.provider;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.mcp.McpToolExecutor;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.McpTransport;
import dev.langchain4j.mcp.protocol.McpClientMessage;
import dev.langchain4j.mcp.protocol.McpClientMethod;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class McpToolsListSchemaCompatTransportTests {

	private final JsonMapper objectMapper = JsonMapper.builder().build();

	@Test
	void normalizeToolsListResponseRemovesTopLevelAnyOfOnly() throws Exception {
		String response = """
				{
				  "jsonrpc": "2.0",
				  "id": 2,
				  "result": {
				    "tools": [
				      {
				        "name": "map_reverse_geocode",
				        "inputSchema": {
				          "type": "object",
				          "anyOf": [
				            { "required": ["latitude", "longitude"] },
				            { "required": ["lat", "lng"] }
				          ],
				          "properties": {
				            "lat": { "type": "number" },
				            "lng": { "type": "number" }
				          }
				        }
				      }
				    ]
				  }
				}
				""";

		String normalized = McpToolsListSchemaCompatTransport.normalizeToolsListResponse(
				new McpClientMessage(2L, McpClientMethod.TOOLS_LIST), response);

		JsonNode inputSchema = objectMapper.readTree(normalized).at("/result/tools/0/inputSchema");
		assertThat(inputSchema.has("anyOf")).isFalse();
		assertThat(inputSchema.at("/properties/lat/type").asText()).isEqualTo("number");
	}

	@Test
	void cancellationPropagatesToDelegateOperation() {
		TestMcpTransport delegate = new TestMcpTransport();
		McpTransport transport = McpToolsListSchemaCompatTransport.wrap(delegate);
		McpClientMessage request = new McpClientMessage(7L, McpClientMethod.TOOLS_CALL);

		CompletableFuture<String> result = transport.sendRequest(request);
		result.cancel(true);

		assertThat(delegate.operation).isCancelled();
	}

	@Test
	void protocolStateAndCancellationRequirementAreDelegated() {
		TestMcpTransport delegate = new TestMcpTransport();
		McpTransport transport = McpToolsListSchemaCompatTransport.wrap(delegate);

		transport.setModernProtocol(true);
		transport.setProtocolVersion("2026-07-28");

		assertThat(delegate.modernProtocol).isTrue();
		assertThat(delegate.protocolVersion).isEqualTo("2026-07-28");
		assertThat(transport.requiresCancellationNotification()).isFalse();
	}

	@Test
	void chatCancellationUnblocksToolWaitingOnTransport() throws Exception {
		TestMcpTransport delegate = new TestMcpTransport();
		McpTransport transport = McpToolsListSchemaCompatTransport.wrap(delegate);
		McpChatCancellation cancellation = new McpChatCancellation();
		McpClientMessage request = new McpClientMessage(8L, McpClientMethod.TOOLS_CALL);

		CompletableFuture<String> toolExecution = CompletableFuture.supplyAsync(() -> cancellation
			.wrap((toolRequest, memoryId) -> transport.sendRequest(request).join())
			.execute(null, "conversation"));
		assertThat(delegate.operationStarted.await(1, TimeUnit.SECONDS)).isTrue();

		cancellation.cancel();

		assertThatThrownBy(() -> toolExecution.get(1, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class);
		assertThat(delegate.operation).isCancelled();
		assertThat(delegate.notification.get().method).isEqualTo(McpClientMethod.NOTIFICATION_CANCELLED);
	}

	@Test
	void chatCancellationUnblocksDefaultMcpClientToolExecution() throws Exception {
		TestMcpTransport delegate = new TestMcpTransport();
		McpTransport transport = McpToolsListSchemaCompatTransport.wrap(delegate);
		McpChatCancellation cancellation = new McpChatCancellation();
		ToolExecutionRequest request = ToolExecutionRequest.builder()
			.id("tool-call-1")
			.name("slow-tool")
			.arguments("{}")
			.build();

		try (McpClient client = new DefaultMcpClient.Builder().transport(transport)
			.protocolVersion("2024-11-05")
			.autoHealthCheck(false)
			.build()) {
			CompletableFuture<String> toolExecution = CompletableFuture.supplyAsync(() -> cancellation
				.wrap(new McpToolExecutor(client))
				.execute(request, "conversation"));
			assertThat(delegate.operationStarted.await(1, TimeUnit.SECONDS)).isTrue();

			cancellation.cancel();

			assertThatThrownBy(() -> toolExecution.get(1, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class);
			assertThat(delegate.operation).isCancelled();
		}
	}

	private static final class TestMcpTransport implements McpTransport {

		private final CompletableFuture<String> operation = new CompletableFuture<>();

		private final CountDownLatch operationStarted = new CountDownLatch(1);

		private final AtomicReference<McpClientMessage> notification = new AtomicReference<>();

		private boolean modernProtocol;

		private String protocolVersion;

		@Override
		public void start(dev.langchain4j.mcp.client.transport.McpOperationHandler messageHandler) {
		}

		@Override
		public CompletableFuture<String> sendInitializeRequest(dev.langchain4j.mcp.protocol.McpInitializeRequest request) {
			ObjectNode response = JsonMapper.builder().build().createObjectNode();
			ObjectNode result = response.putObject("result");
			result.put("protocolVersion", "2024-11-05");
			result.putObject("capabilities").putObject("tools");
			result.putObject("serverInfo").put("name", "test").put("version", "1");
			return CompletableFuture.completedFuture(response.toString());
		}

		@Override
		public CompletableFuture<String> sendRequest(McpClientMessage request) {
			if (request.method == McpClientMethod.TOOLS_LIST) {
				return CompletableFuture.completedFuture(toolsListResponse(request.getId()));
			}
			operationStarted.countDown();
			return operation;
		}

		@Override
		public CompletableFuture<String> sendRequest(dev.langchain4j.mcp.client.McpCallContext context) {
			if (context.message().method == McpClientMethod.TOOLS_LIST) {
				return CompletableFuture.completedFuture(toolsListResponse(context.message().getId()));
			}
			operationStarted.countDown();
			return operation;
		}

		@Override
		public void sendMessage(McpClientMessage request) {
			notification.set(request);
		}

		@Override
		public void sendMessage(dev.langchain4j.mcp.client.McpCallContext context) {
			notification.set(context.message());
		}

		@Override
		public void checkHealth() {
		}

		@Override
		public void onFailure(Runnable actionOnFailure) {
		}

		@Override
		public void setModernProtocol(boolean modernProtocol) {
			this.modernProtocol = modernProtocol;
		}

		@Override
		public void setProtocolVersion(String protocolVersion) {
			this.protocolVersion = protocolVersion;
		}

		@Override
		public boolean requiresCancellationNotification() {
			return false;
		}

		@Override
		public void close() throws IOException {
		}

		private String toolsListResponse(Long requestId) {
			ObjectNode response = JsonMapper.builder().build().createObjectNode();
			response.put("jsonrpc", "2.0");
			response.put("id", requestId);
			ObjectNode tool = response.putObject("result").putArray("tools").addObject();
			tool.put("name", "slow-tool");
			tool.put("description", "slow tool");
			tool.putObject("inputSchema").put("type", "object");
			return response.toString();
		}
	}

}
