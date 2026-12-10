package com.shiwensoft.frame.common.idempotent.aspect;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import com.shiwensoft.frame.common.idempotent.annotation.Idempotent;
import com.shiwensoft.frame.common.idempotent.exception.IdempotentException;
import com.shiwensoft.frame.common.idempotent.expression.KeyResolver;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.redisson.api.RMapCache;
import org.redisson.api.RedissonClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IdempotentAspectTests {

	@Test
	@SuppressWarnings("unchecked")
	void rejectedRequestPreservesOriginalEntryAndExpiration() throws NoSuchMethodException {
		AtomicLong clock = new AtomicLong();
		Map<String, CacheEntry> entries = new HashMap<>();
		RMapCache<String, Object> cache = mock(RMapCache.class, invocation -> {
			String operation = invocation.getMethod().getName();
			if ((operation.equals("put") || operation.equals("putIfAbsent")) && invocation.getArguments().length == 4) {
				String key = invocation.getArgument(0);
				CacheEntry existing = entries.get(key);
				if (existing != null && existing.expiresAt() <= clock.get()) {
					entries.remove(key);
					existing = null;
				}
				if (existing == null || operation.equals("put")) {
					long ttl = invocation.getArgument(2);
					TimeUnit unit = invocation.getArgument(3);
					entries.put(key, new CacheEntry(invocation.getArgument(1), clock.get() + unit.toMillis(ttl)));
				}
				return existing == null ? null : existing.value();
			}
			if (operation.equals("isEmpty")) {
				return entries.isEmpty();
			}
			return Answers.RETURNS_DEFAULTS.answer(invocation);
		});
		RedissonClient redisson = mock(RedissonClient.class);
		when(redisson.<String, Object>getMapCache("idempotent")).thenReturn(cache);
		IdempotentAspect aspect = new IdempotentAspect(redisson, mock(KeyResolver.class));
		JoinPoint joinPoint = mock(JoinPoint.class);
		MethodSignature signature = mock(MethodSignature.class);
		when(joinPoint.getSignature()).thenReturn(signature);
		when(signature.getMethod()).thenReturn(Endpoint.class.getDeclaredMethod("submit"));
		when(joinPoint.getArgs()).thenReturn(new Object[0]);
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/submit");
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
		try {
			aspect.beforePointCut(joinPoint);
			aspect.afterPointCut(joinPoint);
			CacheEntry original = entries.get("/submit[]");
			assertThat(original).isNotNull();
			assertThat(original.expiresAt()).isEqualTo(10_000);

			clock.set(9_000);
			assertThatThrownBy(() -> aspect.beforePointCut(joinPoint)).isInstanceOf(IdempotentException.class);
			assertThat(entries.get("/submit[]")).isEqualTo(original);

			clock.set(11_000);
			assertThatCode(() -> aspect.beforePointCut(joinPoint)).doesNotThrowAnyException();
			assertThat(entries.get("/submit[]").expiresAt()).isEqualTo(21_000);
		}
		finally {
			aspect.afterPointCut(joinPoint);
			RequestContextHolder.resetRequestAttributes();
		}
	}

	private record CacheEntry(Object value, long expiresAt) {
	}

	private static class Endpoint {

		@Idempotent(expireTime = 10)
		void submit() {
		}

	}

}
