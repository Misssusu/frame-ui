package com.shiwensoft.frame.flow.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.common.security.service.FrameUser;
import com.shiwensoft.frame.flow.dto.FormPermissionConfig;
import com.shiwensoft.frame.flow.dto.Node;
import com.shiwensoft.frame.flow.dto.OpenProcessFormDto;
import com.shiwensoft.frame.flow.dto.ProcessNodeRecordAssignUserParamDto;
import com.shiwensoft.frame.flow.entity.Process;
import com.shiwensoft.frame.flow.service.impl.ProcessServiceImpl;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.flowable.engine.RepositoryService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;

class FormPermissionServiceTests {

	private final ObjectMapper mapper = new ObjectMapper();

	@Test
	void queriesWebhookAndOverlaysPermissionsWithoutMutatingStaticConfiguration() throws Exception {
		var requests = new LinkedBlockingQueue<JsonNode>();
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/permissions", exchange -> {
			try (exchange) {
				requests.add(mapper.readTree(exchange.getRequestBody()));
				byte[] body = "{\"code\":0,\"data\":{\"a\":\"H\",\"b\":\"E\"}}".getBytes(StandardCharsets.UTF_8);
				exchange.sendResponseHeaders(200, body.length);
				exchange.getResponseBody().write(body);
			}
		});
		server.start();
		try {
			Node node = node(server);
			Map<String, String> original = Map.of("a", "E", "b", "R", "c", "R");
			node.setFormPerms(original);
			ProcessNodeRecordAssignUserParamDto context = new ProcessNodeRecordAssignUserParamDto();
			context.setProcessDefinitionId("leave:1:definition");
			context.setUserId(1001L);
			context.setData("{\"businessType\":2}");
			FormPermissionService service = new FormPermissionService(mapper);
			Process process = process();
			process.setProcess(mapper.writeValueAsString(node));
			process.setUniqueId("deployment");
			process.setFormItems("[{\"field\":\"a\",\"value\":1},{\"field\":\"b\",\"value\":\"default\"},{\"field\":\"c\"}]");
			RepositoryService repository = mock(RepositoryService.class, RETURNS_DEEP_STUBS);
			when(repository.createProcessDefinitionQuery().deploymentId("deployment").singleResult().getId())
				.thenReturn("leave:1:definition");
			ProcessServiceImpl opening = new ProcessServiceImpl(null, repository, null, mapper, null, null, service) {
				@Override
				public Process getByFlowId(String flowId) {
					return process;
				}
			};
			try {
				FrameUser user = mock(FrameUser.class);
				when(user.getId()).thenReturn(1001L);
				SecurityContextHolder.getContext().setAuthentication(
						new UsernamePasswordAuthenticationToken(user, "unused", List.of()));
				OpenProcessFormDto input = new OpenProcessFormDto();
				input.setFlowId("leave");
				input.setInitialData(Map.of("businessType", 2, "b", "draft"));
				var opened = opening.openForm(input).getData();
				assertThat(opened.getFormPerms()).isEqualTo(Map.of("a", "H", "b", "E", "c", "R"));
				assertThat(opened.getFormData()).containsEntry("a", 1).containsEntry("b", "draft")
					.containsEntry("businessType", 2);
			}
			finally {
				SecurityContextHolder.clearContext();
			}
			JsonNode request = requests.poll(1, TimeUnit.SECONDS);
			assertThat(request.get("data").isTextual()).isTrue();
			assertThat(mapper.readTree(request.get("data").asText()).get("businessType").asInt()).isEqualTo(2);
			assertThat(request.get("userId").asLong()).isEqualTo(1001L);
			assertThat(request.get("taskId").isNull()).isTrue();
			assertThat(request.has("taskType")).isFalse();
			assertThat(node.getFormPerms()).isEqualTo(original);
			// 抄送仍然只读；关闭 REST 后不再外调。
			node.setType(2);
			assertThat(service.resolve(node, process(), original, context)).containsEntry("b", "R");
			requests.clear();
			node.getFormPermissionConfig().setEnabled(false);
			assertThat(service.resolve(node, process(), original, context)).isEqualTo(original);
			assertThat(requests.poll(100, TimeUnit.MILLISECONDS)).isNull();
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void invalidResponseBlocksTheWholeFormAndIsNotRetried() throws Exception {
		var requests = new LinkedBlockingQueue<Boolean>();
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/permissions", exchange -> {
			try (exchange) {
				requests.add(true);
				byte[] body = "{\"code\":0,\"data\":{\"a\":\"H\",\"unknown\":\"E\"}}".getBytes(StandardCharsets.UTF_8);
				exchange.sendResponseHeaders(200, body.length);
				exchange.getResponseBody().write(body);
			}
		});
		server.start();
		try {
			Map<String, String> original = Map.of("a", "E");
			assertThatThrownBy(() -> new FormPermissionService(mapper).resolve(node(server), process(), original,
					new ProcessNodeRecordAssignUserParamDto()))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("表单权限加载失败，无法填写或办理");
			assertThat(requests.poll(1, TimeUnit.SECONDS)).isTrue();
			assertThat(requests.poll(100, TimeUnit.MILLISECONDS)).isNull();
			assertThat(original).containsEntry("a", "E");
		}
		finally {
			server.stop(0);
		}
	}

	private Node node(HttpServer server) {
		FormPermissionConfig config = new FormPermissionConfig();
		config.setEnabled(true);
		config.setUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/permissions");
		Node node = new Node();
		node.setId("root");
		node.setType(0);
		node.setName("发起人");
		node.setFormPermissionConfig(config);
		return node;
	}

	private Process process() {
		Process process = new Process();
		process.setFlowId("leave");
		process.setFormConfig("{\"formType\":10}");
		process.setFormItems("[{\"field\":\"a\"},{\"field\":\"b\"},{\"field\":\"c\"}]");
		return process;
	}

}
