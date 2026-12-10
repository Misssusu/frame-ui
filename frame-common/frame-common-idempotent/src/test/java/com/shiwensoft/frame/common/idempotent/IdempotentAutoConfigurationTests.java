package com.shiwensoft.frame.common.idempotent;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.ClusterServersConfig;
import org.redisson.config.Config;
import org.redisson.config.SentinelServersConfig;
import org.springframework.boot.data.redis.autoconfigure.DataRedisProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.withSettings;

class IdempotentAutoConfigurationTests {

	@Test
	void usesClusterNodesInsteadOfDefaultSingleServer() {
		DataRedisProperties properties = new DataRedisProperties();
		properties.setUsername("cluster-user");
		properties.setPassword("cluster-password");
		properties.setConnectTimeout(Duration.ofSeconds(2));
		properties.setTimeout(Duration.ofSeconds(3));
		DataRedisProperties.Cluster cluster = new DataRedisProperties.Cluster();
		cluster.setNodes(List.of("redis-1:7000", "redis-2:7001", "redis-3:7002"));
		properties.setCluster(cluster);

		RedissonClient client = mock(RedissonClient.class);
		try (MockedStatic<Redisson> redisson = mockStatic(Redisson.class,
				withSettings().mockMaker("mock-maker-inline"))) {
			redisson.when(() -> Redisson.create(any(Config.class))).thenAnswer(invocation -> {
				Config config = invocation.getArgument(0);
				assertThat(config.isClusterConfig()).as("必须使用集群模式连接").isTrue();
				ClusterServersConfig servers = config.useClusterServers();
				assertThat(servers.getNodeAddresses()).containsExactly("redis://redis-1:7000", "redis://redis-2:7001",
						"redis://redis-3:7002");
				assertThat(servers.getUsername()).isEqualTo("cluster-user");
				assertThat(servers.getPassword()).isEqualTo("cluster-password");
				assertThat(servers.getConnectTimeout()).isEqualTo(2000);
				assertThat(servers.getTimeout()).isEqualTo(3000);
				return client;
			});
			assertThat(new IdempotentAutoConfiguration().redissonClient(properties)).isSameAs(client);
		}
	}

	@Test
	void usesSentinelConfigurationInsteadOfDefaultSingleServer() {
		DataRedisProperties properties = new DataRedisProperties();
		properties.setDatabase(2);
		properties.setUsername("data-user");
		properties.setPassword("data-password");
		properties.setConnectTimeout(Duration.ofSeconds(2));
		properties.setTimeout(Duration.ofSeconds(3));
		DataRedisProperties.Sentinel sentinel = new DataRedisProperties.Sentinel();
		sentinel.setMaster("mymaster");
		sentinel.setNodes(List.of("sentinel-1:26379", "sentinel-2:26379"));
		sentinel.setUsername("sentinel-user");
		sentinel.setPassword("sentinel-password");
		properties.setSentinel(sentinel);

		RedissonClient client = mock(RedissonClient.class);
		try (MockedStatic<Redisson> redisson = mockStatic(Redisson.class,
				withSettings().mockMaker("mock-maker-inline"))) {
			redisson.when(() -> Redisson.create(any(Config.class))).thenAnswer(invocation -> {
				Config config = invocation.getArgument(0);
				assertThat(config.isSentinelConfig()).as("必须使用哨兵模式连接").isTrue();
				SentinelServersConfig servers = config.useSentinelServers();
				assertThat(servers.getMasterName()).isEqualTo("mymaster");
				assertThat(servers.getSentinelAddresses()).containsExactly("redis://sentinel-1:26379",
						"redis://sentinel-2:26379");
				assertThat(servers.getSentinelUsername()).isEqualTo("sentinel-user");
				assertThat(servers.getSentinelPassword()).isEqualTo("sentinel-password");
				assertThat(servers.getUsername()).isEqualTo("data-user");
				assertThat(servers.getPassword()).isEqualTo("data-password");
				assertThat(servers.getDatabase()).isEqualTo(2);
				assertThat(servers.getConnectTimeout()).isEqualTo(2000);
				assertThat(servers.getTimeout()).isEqualTo(3000);
				return client;
			});
			assertThat(new IdempotentAutoConfiguration().redissonClient(properties)).isSameAs(client);
		}
	}

}
