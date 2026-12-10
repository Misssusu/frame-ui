package com.shiwensoft.frame.aigc.support.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link AiGatewayClientIpResolver} 转发头解析测试。
 *
 * @author frame
 * @date 2026/08/18
 */
class AiGatewayClientIpResolverTests {

	private final AiGatewayClientIpResolver resolver = new AiGatewayClientIpResolver();

	@Test
	void prefersLeftmostForwardedHop() {
		assertThat(resolver.resolve(request("10.0.0.8", "203.0.113.9, 10.0.0.7"))).isEqualTo("203.0.113.9");
	}

	@Test
	void fallsBackToRemoteAddressWhenForwardedHeaderMissing() {
		assertThat(resolver.resolve(request("198.51.100.7", null))).isEqualTo("198.51.100.7");
	}

	@Test
	void skipsInvalidForwardedHopsAndAcceptsPortOrBrackets() {
		assertThat(resolver.resolve(request("10.0.0.8", "unknown, 203.0.113.9:8080"))).isEqualTo("203.0.113.9");
		assertThat(resolver.resolve(request("10.0.0.8", "[2001:db8::1], 10.0.0.7"))).isEqualTo("2001:db8::1");
	}

	@Test
	void returnsUnavailableWhenNoAddressCanBeNormalized() {
		assertThat(resolver.resolve(request("unknown", "unknown"))).isNull();
	}

	private MockHttpServletRequest request(String remoteAddress, String forwardedFor) {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRemoteAddr(remoteAddress);
		if (forwardedFor != null) {
			request.addHeader("X-Forwarded-For", forwardedFor);
		}
		return request;
	}

}
