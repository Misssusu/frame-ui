package com.shiwensoft.frame.aigc.vo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.enums.AipptSseEventType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AipptSseEventTests {

	@Test
	void timestampSerializesAsEpochMillisNumber() throws Exception {
		JsonNode json = new ObjectMapper().readTree(
				new ObjectMapper().writeValueAsBytes(AipptSseEvent.of(AipptSseEventType.OUTLINE_CHUNK, "内容")));

		assertThat(json.get("timestamp").isIntegralNumber()).isTrue();
		assertThat(json.get("timestamp").longValue()).isPositive();
	}

}
