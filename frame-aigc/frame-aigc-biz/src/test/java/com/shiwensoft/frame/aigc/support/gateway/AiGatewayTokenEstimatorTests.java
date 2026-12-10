package com.shiwensoft.frame.aigc.support.gateway;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link AiGatewayTokenEstimator} 按码点估算测试。
 *
 * @author frame
 * @date 2026/08/15
 */
class AiGatewayTokenEstimatorTests {

	private final AiGatewayTokenEstimator estimator = new AiGatewayTokenEstimator();

	@Test
	void estimatesByUnicodeCodePointsInsteadOfUtf8Bytes() {
		byte[] body = "{\"model\":\"qwen\",\"messages\":\"你好\"}".getBytes(StandardCharsets.UTF_8);
		AiGatewayTokenEstimator.Estimate estimate = estimator.estimate(null, body, "qwen-plus");
		assertThat(estimate.promptTokens()).isEqualTo(new String(body, StandardCharsets.UTF_8).codePointCount(0,
				new String(body, StandardCharsets.UTF_8).length()));
		assertThat(estimate.promptTokens()).isLessThan(body.length);
		assertThat(estimate.name()).isEqualTo("qwen-char-upper-bound");
	}

	@Test
	void emptyBodyStillReservesOneToken() {
		AiGatewayTokenEstimator.Estimate estimate = estimator.estimate(null, new byte[0], "gpt-4o");
		assertThat(estimate.promptTokens()).isEqualTo(1L);
		assertThat(estimate.name()).isEqualTo("openai-char-upper-bound");
	}

}
