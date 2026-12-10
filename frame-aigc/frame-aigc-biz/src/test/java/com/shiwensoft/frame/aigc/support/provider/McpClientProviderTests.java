package com.shiwensoft.frame.aigc.support.provider;

import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.entity.AiMcpConfigEntity;
import dev.langchain4j.mcp.client.McpClient;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Queue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class McpClientProviderTests {

	@Test
	void retiredClientClosesAfterLastLeaseIsReleased() throws Exception {
		McpClient client = mock(McpClient.class);
		TestMcpClientProvider provider = new TestMcpClientProvider(client);
		AiMcpConfigEntity config = config(1L, "old-name");

		McpClientProvider.McpClientLease first = provider.acquireMcpClient(config);
		McpClientProvider.McpClientLease second = provider.acquireMcpClient(config);
		provider.removeMcpClient(config);

		verify(client, never()).close();
		first.close();
		verify(client, never()).close();
		second.close();

		verify(client).close();
		assertThat(provider.creationCount).isEqualTo(1);
	}

	@Test
	void cacheUsesStableIdAndCreatesReplacementAfterRetirement() throws Exception {
		McpClient firstClient = mock(McpClient.class);
		McpClient secondClient = mock(McpClient.class);
		TestMcpClientProvider provider = new TestMcpClientProvider(firstClient, secondClient);
		AiMcpConfigEntity original = config(1L, "before-rename");
		AiMcpConfigEntity renamed = config(1L, "after-rename");

		try (McpClientProvider.McpClientLease first = provider.acquireMcpClient(original);
				McpClientProvider.McpClientLease same = provider.acquireMcpClient(renamed)) {
			assertThat(first.client()).isSameAs(firstClient);
			assertThat(same.client()).isSameAs(firstClient);
		}

		provider.removeMcpClient(original);
		try (McpClientProvider.McpClientLease replacement = provider.acquireMcpClient(renamed)) {
			assertThat(replacement.client()).isSameAs(secondClient);
		}

		verify(firstClient).close();
		assertThat(provider.creationCount).isEqualTo(2);
	}

	@Test
	void shutdownClosesClientsEvenWhenLeaseIsStillActive() throws Exception {
		McpClient client = mock(McpClient.class);
		TestMcpClientProvider provider = new TestMcpClientProvider(client);
		McpClientProvider.McpClientLease lease = provider.acquireMcpClient(config(1L, "mcp"));
		assertThat(lease.client()).isSameAs(client);

		provider.destroy();
		lease.close();

		verify(client).close();
	}

	private static AiMcpConfigEntity config(Long id, String name) {
		AiMcpConfigEntity config = new AiMcpConfigEntity();
		config.setMcpId(id);
		config.setName(name);
		return config;
	}

	private static final class TestMcpClientProvider extends McpClientProvider {

		private final Queue<McpClient> clients = new ArrayDeque<>();

		private int creationCount;

		private TestMcpClientProvider(McpClient... clients) {
			super(new AiKnowledgeProperties());
			this.clients.addAll(java.util.List.of(clients));
		}

		@Override
		protected McpClient createMcpClient(AiMcpConfigEntity mcpConfig) {
			creationCount++;
			return clients.remove();
		}
	}

}
