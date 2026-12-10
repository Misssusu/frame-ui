package com.shiwensoft.frame.aigc.support.a2a;

import com.shiwensoft.frame.aigc.config.properties.A2aAgentProperties;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;

class AgentContextManagerTests {

	@TempDir
	Path root;

	private final AioAgentRuntime runtime = mock(AioAgentRuntime.class);

	private AgentContextManager manager;

	@BeforeEach
	void setup() {
		var properties = new A2aAgentProperties();
		manager = new AgentContextManager(properties, runtime,
				new AgentWorkspaceManager(mock(AiSkillsService.class), runtime));
	}

	@AfterEach
	void shutdown() {
		manager.shutdown();
	}

	@Test
	void reusesUserContextAcrossConversationsAndKeepsWorkspaceAfterContainerEviction() throws Exception {
		var first = manager.acquire(request("chat-a"), "alice");
		String firstConversation = first.conversationKey;
		var worker = new AioAgentRuntime.Worker("alice-worker", URI.create("http://localhost:12345"), "token",
				List.of("alice-data"));
		first.worker = worker;
		manager.release(first);

		var second = manager.acquire(request("chat-b"), "alice");
		assertThat(second).isSameAs(first);
		assertThat(second.worker).isSameAs(worker);
		assertThat(second.conversationKey).isNotEqualTo(firstConversation);
		manager.removeConversation("chat-a", "alice");
		verify(runtime, never()).stop(any());
		manager.release(second);

		var otherUser = manager.acquire(request("chat-a"), "bob");
		assertThat(otherUser.workspace).isNotEqualTo(first.workspace);
		manager.release(otherUser);
		manager.remove(first);
		verify(runtime).stop(worker);
		var restored = manager.acquire(request("chat-a"), "alice");
		assertThat(restored.workspace).isEqualTo(first.workspace);
		assertThat(restored.conversationKey).isEqualTo(firstConversation);
		assertThat(restored.workspace).doesNotExist();
	}

	@Test
	void releasedAutomationKeepsSandboxUntilThirtyIdleMinutes() throws Exception {
		var request = AgentExecutionRequest.builder().scenario(AgentScenario.SUPER_AGENT)
			.contextId("automation-run").closeAfterTurn(true).build();
		var context = manager.acquire(request, "automation-user");
		var worker = new AioAgentRuntime.Worker("test-worker", URI.create("http://localhost:12345"), "token", List.of());
		context.worker = worker;
		manager.release(context);

		context.lastAccess = Instant.now().minus(Duration.ofMinutes(29));
		manager.maintain();
		verify(runtime, never()).stop(worker);
		assertThat(manager.acquire(request, "automation-user")).isSameAs(context);
		context.lastAccess = Instant.now().minus(Duration.ofMinutes(31));
		manager.maintain();
		verify(runtime, never()).stop(worker);

		manager.release(context);
		context.lastAccess = Instant.now().minus(Duration.ofMinutes(31));
		manager.maintain();
		verify(runtime).stop(worker);
	}

	@Test
	void rejectsConcurrentRequestsForSameUsernameWithoutAllocatingAnotherWorkspace() throws Exception {
		var running = manager.acquire(request("chat-a"), "alice");
		assertThatThrownBy(() -> manager.acquire(request("chat-b"), "alice"))
			.isInstanceOf(AgentExecutionException.class)
			.hasMessageContaining("当前用户的 Agent 正在执行任务");
		try (var paths = Files.list(root)) {
			assertThat(paths.toList()).isEmpty();
		}
		manager.release(running);
		assertThat(manager.acquire(request("chat-b"), "alice")).isSameAs(running);
	}

	@Test
	void failedRemovalKeepsUserReservedUntilRetrySucceeds() throws Exception {
		var context = manager.acquire(request("chat-a"), "alice");
		var worker = new AioAgentRuntime.Worker("worker", null, "token", List.of("data"));
		context.worker = worker;
		doThrow(new AgentExecutionException("AIO unavailable")).when(runtime).stop(worker);
		manager.remove(context);
		assertThatThrownBy(() -> manager.acquire(request("chat-b"), "alice"))
			.isInstanceOf(AgentExecutionException.class);
		assertThat(context.worker).isSameAs(worker);
		manager.release(context);
		doNothing().when(runtime).stop(worker);
		manager.maintain();
		assertThat(manager.acquire(request("chat-b"), "alice")).isNotSameAs(context);
	}

	@Test
	void cancelledTurnKeepsWorkspaceReservedUntilLocalCleanupFinishes() throws Exception {
		var context = manager.acquire(request("cancelled"), "alice");
		manager.remove(context);
		manager.maintain();
		assertThatThrownBy(() -> manager.acquire(request("retry"), "alice"))
			.isInstanceOf(AgentExecutionException.class);
		manager.release(context);
		assertThat(manager.acquire(request("retry"), "alice")).isNotSameAs(context);
	}

	private AgentExecutionRequest request(String id) {
		return AgentExecutionRequest.builder().scenario(AgentScenario.SUPER_AGENT).contextId(id).build();
	}

}
