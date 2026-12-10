package com.shiwensoft.frame.aigc.support.gateway;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.PreparedAccounts;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * AIGC 模块本地 Redis Lua 限流器。
 *
 * @author frame
 * @date 2026/08/15
 */
@Component
@RequiredArgsConstructor
public class AiGatewayRateLimiter {

	private static final long MINUTE_MILLIS = 60_000L;

	private static final long CONCURRENCY_LEASE_MILLIS = 10 * MINUTE_MILLIS;

	private static final DefaultRedisScript<Long> TOKEN_BUCKET_SCRIPT = new DefaultRedisScript<>("""
			local now = tonumber(ARGV[1])
			local amount = tonumber(ARGV[2])
			local nextTokens = {}
			for i, key in ipairs(KEYS) do
			  local capacity = tonumber(ARGV[2 + i])
			  local values = redis.call('HMGET', key, 'tokens', 'updated')
			  local tokens = tonumber(values[1]) or capacity
			  local updated = tonumber(values[2]) or now
			  tokens = math.min(capacity, tokens + math.max(0, now - updated) * capacity / 60000)
			  if tokens < amount then return 0 end
			  nextTokens[i] = tokens - amount
			end
			for i, key in ipairs(KEYS) do
			  redis.call('HSET', key, 'tokens', nextTokens[i], 'updated', now)
			  redis.call('PEXPIRE', key, 120000)
			end
			return 1
			""", Long.class);

	private static final DefaultRedisScript<Long> ACQUIRE_CONCURRENCY_SCRIPT = new DefaultRedisScript<>("""
			for i, key in ipairs(KEYS) do
			  local current = tonumber(redis.call('GET', key) or '0')
			  local limit = tonumber(ARGV[i])
			  if current >= limit then return 0 end
			end
			for i, key in ipairs(KEYS) do
			  redis.call('INCR', key)
			  redis.call('PEXPIRE', key, ARGV[#KEYS + 1])
			end
			return 1
			""", Long.class);

	private static final DefaultRedisScript<Long> RELEASE_CONCURRENCY_SCRIPT = new DefaultRedisScript<>("""
			for i, key in ipairs(KEYS) do
			  local current = tonumber(redis.call('GET', key) or '0')
			  if current <= 1 then redis.call('DEL', key) else redis.call('DECR', key) end
			end
			return 1
			""", Long.class);

	private final ObjectProvider<StringRedisTemplate> redisTemplates;

	/**
	 * 按用户 RPM 消耗 1 个令牌；未配置限额时直接放行。
	 * @param accounts 已解析的租户/用户限额，userRpm 为 null 表示不限
	 * @throws AiGatewayException 超限或 Redis 不可用
	 */
	public void checkRequestRate(PreparedAccounts accounts) {
		List<LimitKey> limits = new ArrayList<>();
		add(limits, key("rpm", "user", accounts.tenantId(), accounts.username()), accounts.userRpm());
		consume(limits, 1L, "rpm_limit_exceeded", "请求频率超过限制");
	}

	/**
	 * 先占并发槽再按估算 Token 消耗 TPM；失败时回滚并发。
	 * @param accounts 已解析的租户/用户限额，null 表示该维不限
	 * @param estimatedTokens 本次预占 Token，必须大于 0
	 * @throws AiGatewayException 超限或 Redis 不可用
	 */
	public void acquireUpstream(PreparedAccounts accounts, long estimatedTokens) {
		List<LimitKey> concurrency = new ArrayList<>();
		add(concurrency, key("concurrency", "user", accounts.tenantId(), accounts.username()), accounts.userConcurrency());
		acquireConcurrency(concurrency);
		try {
			List<LimitKey> tokenLimits = new ArrayList<>();
			add(tokenLimits, key("tpm", "user", accounts.tenantId(), accounts.username()), accounts.userTpm());
			consume(tokenLimits, estimatedTokens, "tpm_limit_exceeded", "Token 速率超过限制");
		}
		catch (RuntimeException exception) {
			releaseConcurrency(concurrency);
			throw exception;
		}
	}

	/**
	 * 释放本次占用的并发槽；未配置并发限额时为空操作。
	 * @param accounts 与 acquireUpstream 相同的账户快照
	 */
	public void releaseUpstream(PreparedAccounts accounts) {
		List<LimitKey> concurrency = new ArrayList<>();
		add(concurrency, key("concurrency", "user", accounts.tenantId(), accounts.username()), accounts.userConcurrency());
		releaseConcurrency(concurrency);
	}

	private void consume(List<LimitKey> limits, long amount, String code, String message) {
		if (limits.isEmpty()) {
			return;
		}
		List<String> keys = limits.stream().map(LimitKey::key).toList();
		List<String> args = new ArrayList<>();
		args.add(String.valueOf(System.currentTimeMillis()));
		args.add(String.valueOf(amount));
		limits.forEach(limit -> args.add(String.valueOf(limit.limit())));
		Long allowed = execute(TOKEN_BUCKET_SCRIPT, keys, args.toArray());
		if (!Long.valueOf(1L).equals(allowed)) {
			throw AiGatewayException.rate(code, message);
		}
	}

	private void acquireConcurrency(List<LimitKey> limits) {
		if (limits.isEmpty()) {
			return;
		}
		List<String> keys = limits.stream().map(LimitKey::key).toList();
		List<String> args = new ArrayList<>(limits.stream().map(limit -> String.valueOf(limit.limit())).toList());
		args.add(String.valueOf(CONCURRENCY_LEASE_MILLIS));
		Long allowed = execute(ACQUIRE_CONCURRENCY_SCRIPT, keys, args.toArray());
		if (!Long.valueOf(1L).equals(allowed)) {
			throw AiGatewayException.rate("concurrency_limit_exceeded", "并发调用数超过限制");
		}
	}

	private void releaseConcurrency(List<LimitKey> limits) {
		if (!limits.isEmpty()) {
			execute(RELEASE_CONCURRENCY_SCRIPT, limits.stream().map(LimitKey::key).toList());
		}
	}

	private <T> T execute(DefaultRedisScript<T> script, List<String> keys, Object... args) {
		StringRedisTemplate template = redisTemplates.getIfAvailable();
		if (template == null) {
			throw AiGatewayException.storage("限流状态不可用");
		}
		try {
			return template.execute(script, keys, args);
		}
		catch (AiGatewayException exception) {
			throw exception;
		}
		catch (Exception exception) {
			throw AiGatewayException.storage("限流状态不可用", exception);
		}
	}

	private void add(List<LimitKey> limits, String key, Number limit) {
		if (limit != null) {
			limits.add(new LimitKey(key, limit.longValue()));
		}
	}

	private String key(String kind, String level, Long tenantId, String username) {
		return StrUtil.join(StrUtil.COLON, "frame", "ai-gateway", kind, tenantId, level, username);
	}

	private record LimitKey(String key, long limit) {
	}

}
