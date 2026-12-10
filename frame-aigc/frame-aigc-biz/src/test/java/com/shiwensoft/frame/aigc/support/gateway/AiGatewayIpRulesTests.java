package com.shiwensoft.frame.aigc.support.gateway;

import org.junit.jupiter.api.Test;

import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link AiGatewayIpRules} IP 规则规范化与匹配测试。
 *
 * @author frame
 * @date 2026/08/18
 */
class AiGatewayIpRulesTests {

	@Test
	void normalizesExactWildcardAndCidrRules() {
		String normalized = AiGatewayIpRules.normalize("192.168.1.5, 192.168.1.*\n"
				+ "2001:0db8:0:0:0:0:0:1\n10.2.3.4/8\n2001:db8::1/64\n192.168.1.5");

		assertThat(normalized).isEqualTo("192.168.1.5\n192.168.1.0/24\n2001:db8::1\n10.0.0.0/8\n2001:db8::/64");
	}

	@Test
	void matchesIpv4Ipv6CidrAndMappedIpv4() {
		String rules = AiGatewayIpRules.normalize("192.168.1.*, 10.0.0.0/8, 2001:db8::/32, 203.0.113.9");

		assertThat(AiGatewayIpRules.allows(rules, "192.168.1.88")).isTrue();
		assertThat(AiGatewayIpRules.allows(rules, "10.20.30.40")).isTrue();
		assertThat(AiGatewayIpRules.allows(rules, "2001:db8:1::8")).isTrue();
		assertThat(AiGatewayIpRules.allows(rules, "::ffff:203.0.113.9")).isTrue();
		assertThat(AiGatewayIpRules.allows(rules, "198.51.100.7")).isFalse();
	}

	@Test
	void rejectsEveryInvalidRuleWithoutSilentlyDroppingIt() {
		assertThatThrownBy(() -> AiGatewayIpRules.normalize("192.*.1.*, example.com, *.*.*.*, 10.0.0.0/+8"))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("192.*.1.*")
			.hasMessageContaining("example.com")
			.hasMessageContaining("*.*.*.*")
			.hasMessageContaining("10.0.0.0/+8");
	}

	@Test
	void rejectsCorruptedRulesEvenWhenAnEarlierRuleMatches() {
		assertThatThrownBy(() -> AiGatewayIpRules.matchesAny("192.168.1.1\ninvalid", "192.168.1.1"))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void normalizesForwardedHopsWithPortAndBrackets() {
		assertThat(AiGatewayIpRules.normalizeAddress("[2001:db8::1]")).isEqualTo("2001:db8::1");
		assertThat(AiGatewayIpRules.normalizeAddress("[2001:db8::1]:443")).isEqualTo("2001:db8::1");
		assertThat(AiGatewayIpRules.normalizeAddress("203.0.113.9:8080")).isEqualTo("203.0.113.9");
	}

	@Test
	void allowsClientAddressesWrittenAsForwardedHops() {
		String rules = AiGatewayIpRules.normalize("203.0.113.9, 2001:db8::1");

		assertThat(AiGatewayIpRules.allows(rules, "203.0.113.9:8080")).isTrue();
		assertThat(AiGatewayIpRules.allows(rules, "[2001:db8::1]")).isTrue();
	}

	@Test
	void rejectsMoreThanOneHundredRules() {
		String rules = IntStream.rangeClosed(1, 101)
			.mapToObj(index -> "10.0.0." + index)
			.collect(java.util.stream.Collectors.joining("\n"));

		assertThatThrownBy(() -> AiGatewayIpRules.normalize(rules))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("100");
	}

}
