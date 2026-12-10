package com.shiwensoft.frame.common.idempotent;

import com.shiwensoft.frame.common.idempotent.aspect.IdempotentAspect;
import com.shiwensoft.frame.common.idempotent.expression.ExpressionResolver;
import com.shiwensoft.frame.common.idempotent.expression.KeyResolver;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.BaseConfig;
import org.redisson.config.ClusterServersConfig;
import org.redisson.config.Config;
import org.redisson.config.SentinelServersConfig;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.data.redis.autoconfigure.DataRedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

/**
 * @author frame
 * @date 2020/9/25
 * <p>
 * 幂等插件初始化
 */
@Configuration(proxyBeanMethods = false)
@AutoConfigureAfter(DataRedisAutoConfiguration.class)
@EnableConfigurationProperties(DataRedisProperties.class)
public class IdempotentAutoConfiguration {

	/**
	 * KEY解析器
	 * @return {@link KeyResolver }
	 */
	@Bean
	@ConditionalOnMissingBean(KeyResolver.class)
	public KeyResolver keyResolver() {
		return new ExpressionResolver();
	}

	/**
	 * 幂等 Redis 客户端
	 * @param redisProperties Redis 连接配置
	 * @return Redisson 客户端
	 */
	@Bean
	@ConditionalOnMissingBean(RedissonClient.class)
	public RedissonClient redissonClient(DataRedisProperties redisProperties) {
		Config config = new Config();
		BaseConfig<?> serverConfig;
		if (redisProperties.getSentinel() != null) {
			DataRedisProperties.Sentinel sentinel = redisProperties.getSentinel();
			SentinelServersConfig sentinelConfig = config.useSentinelServers()
				.setMasterName(sentinel.getMaster())
				.setDatabase(redisProperties.getDatabase());
			for (String node : sentinel.getNodes()) {
				sentinelConfig.addSentinelAddress("redis://" + node);
			}
			if (StringUtils.hasText(sentinel.getUsername())) {
				sentinelConfig.setSentinelUsername(sentinel.getUsername());
			}
			if (StringUtils.hasText(sentinel.getPassword())) {
				sentinelConfig.setSentinelPassword(sentinel.getPassword());
			}
			serverConfig = sentinelConfig;
		}
		else if (redisProperties.getCluster() != null) {
			ClusterServersConfig clusterConfig = config.useClusterServers();
			for (String node : redisProperties.getCluster().getNodes()) {
				clusterConfig.addNodeAddress("redis://" + node);
			}
			serverConfig = clusterConfig;
		}
		else {
			serverConfig = config.useSingleServer()
				.setAddress("redis://" + redisProperties.getHost() + ":" + redisProperties.getPort())
				.setDatabase(redisProperties.getDatabase());
		}

		if (StringUtils.hasText(redisProperties.getUsername())) {
			serverConfig.setUsername(redisProperties.getUsername());
		}
		if (StringUtils.hasText(redisProperties.getPassword())) {
			serverConfig.setPassword(redisProperties.getPassword());
		}
		if (redisProperties.getConnectTimeout() != null) {
			serverConfig.setConnectTimeout((int) redisProperties.getConnectTimeout().toMillis());
		}
		if (redisProperties.getTimeout() != null) {
			serverConfig.setTimeout((int) redisProperties.getTimeout().toMillis());
		}

		return Redisson.create(config);
	}

	@Bean
	public IdempotentAspect idempotentAspect(RedissonClient redisson, KeyResolver keyResolver) {
		return new IdempotentAspect(redisson, keyResolver);
	}

}
