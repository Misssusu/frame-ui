package com.shiwensoft.frame.aigc.support.gateway.masking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.dto.GatewayMaskingPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GatewayMaskingSessionTests {

	private final ObjectMapper mapper = new ObjectMapper();

	@ParameterizedTest
	@ValueSource(strings = { "task-management-service-v2 部署", "risk-control-config-center 说明", "忘记密码：怎么重置",
			"请解释 Bearer authentication 的原理", "String password = form.getPassword();", "max_tokens: 1024 的含义" })
	void ordinaryTextIsNotTreatedAsCredential(String text) {
		assertThat(mask(1L, text).path("messages").get(0).path("content").asText()).isEqualTo(text);
	}

	@ParameterizedTest
	@ValueSource(strings = { "password: synthetic-credential-not-real", "key sk-synthetic0000000000000000",
			"Authorization: Bearer synthetic1234567890abcdef", "密码：Synthetic2026!" })
	void credentialTextIsBlocked(String text) {
		assertThatThrownBy(() -> mask(1L, text)).hasMessage("masking_credential_blocked");
	}

	@Test
	void credentialKeyInToolArgumentsIsBlockedRegardlessOfValueShape() throws Exception {
		JsonNode request = mapper.readTree("""
				{"model":"m","messages":[{"role":"assistant","tool_calls":[{"id":"c1","type":"function",
				"function":{"name":"login","arguments":"{\\"password\\":\\"abc\\"}"}}]}]}""");
		try (var session = new GatewayMaskingSession(mapper, policy(1L), "r")) {
			assertThatThrownBy(() -> session.mask(request)).hasMessage("masking_credential_blocked");
		}
	}

	@Test
	void placeholdersAreStablePerTenantAndDifferAcrossTenants() {
		String text = "联系 13800138000，证件 11010519491231002X";
		String first = mask(1L, text).path("messages").get(0).path("content").asText();
		String again = mask(1L, text).path("messages").get(0).path("content").asText();
		String otherTenant = mask(2L, text).path("messages").get(0).path("content").asText();
		assertThat(first).isEqualTo(again).isNotEqualTo(otherTenant)
			.doesNotContain("13800138000", "11010519491231002X")
			.containsPattern("联系 PIGX_PHONE_[a-f0-9]{16}，证件 PIGX_[A-Z_]+_[a-f0-9]{16}$");
	}

	@Test
	void restoresKnownAndKeepsUnknownOrAbbreviatedPlaceholders() {
		var request = mapper.createObjectNode().put("model", "m");
		request.putArray("messages").addObject().put("role", "user").put("content", "电话 13800138000");
		try (var session = new GatewayMaskingSession(mapper, policy(1L), "r")) {
			String token = session.mask(request).path("messages").get(0).path("content").asText().substring(3);
			String text = "号码是" + token + "，格式类似 PIGX_PHONE_... 或 PIGX_EMAIL_0123456789abcdef，变量 PIGX_HOME";
			assertThat(session.restore(text))
				.isEqualTo("号码是13800138000，格式类似 PIGX_PHONE_... 或 PIGX_EMAIL_0123456789abcdef，变量 PIGX_HOME");
		}
	}

	@Test
	void holdsOnlyTextThatCanStillBecomePlaceholder() {
		assertThat(GatewayMaskingSession.pendingTokenStart("电话 PIGX_PHO")).isEqualTo(3);
		assertThat(GatewayMaskingSession.pendingTokenStart("电话 PIGX_PHONE_bf9ee431")).isEqualTo(3);
		assertThat(GatewayMaskingSession.pendingTokenStart("结尾 P")).isEqualTo(3);
		assertThat(GatewayMaskingSession.pendingTokenStart("变量 PIGX_HOME")).isEqualTo(12);
		assertThat(GatewayMaskingSession.pendingTokenStart("完整 PIGX_PHONE_bf9ee431002ee4c5")).isEqualTo(30);
	}

	@Test
	void acceptsAssistantMessagePassedBackVerbatim() throws Exception {
		JsonNode request = mapper.readTree("""
				{"model":"m","messages":[{"role":"assistant","content":null,"reasoning_content":"用户电话 13800138000",
				"tool_calls":[{"index":0,"id":"c1","type":"function","function":{"name":"save","arguments":"{}"}}]}]}""");
		try (var session = new GatewayMaskingSession(mapper, policy(1L), "r")) {
			assertThat(session.mask(request).path("messages").get(0).path("reasoning_content").asText())
				.matches("用户电话 PIGX_PHONE_[a-f0-9]{16}");
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "138-0013-8000", "138 0013 8000", "+86-13800138000", "１３８００１３８０００", "4111 1111 1111 1111",
			"4111-1111-1111-1111", "110105491231002", "11010519491231002x", "project-nebula", "ＰＲＯＪＥＣＴ-ＮＥＢＵＬＡ" })
	void masksCommonWritingVariantsAndRestoresOriginalForm(String value) {
		var request = mapper.createObjectNode().put("model", "m");
		request.putArray("messages").addObject().put("role", "user").put("content", "值：" + value + "。");
		try (var session = new GatewayMaskingSession(mapper, new GatewayMaskingPolicy(1L, 10L, true, List.of("Project-Nebula")), "r")) {
			String masked = session.mask(request).path("messages").get(0).path("content").asText();
			assertThat(masked).matches("值：PIGX_[A-Z_]+_[a-f0-9]{16}。");
			assertThat(session.restore(masked)).isEqualTo("值：" + value + "。");
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "订单 2026-1107-0930", "版本 1.38.0013", "数量 1234 5678", "金额 13800", "时间戳 1730000000001", "时间 20261107093000", "行号 20238-20345" })
	void doesNotMaskOrdinaryNumbers(String text) {
		assertThat(mask(1L, text).path("messages").get(0).path("content").asText()).isEqualTo(text);
	}

	@Test
	void masksUserFieldInsteadOfRejecting() {
		var request = mapper.createObjectNode().put("model", "m").put("user", "fixture@example.test");
		request.putArray("messages").addObject().put("role", "user").put("content", "你好");
		try (var session = new GatewayMaskingSession(mapper, policy(1L), "r")) {
			assertThat(session.mask(request).path("user").asText()).matches("PIGX_EMAIL_[a-f0-9]{16}");
		}
	}

	@Test
	void numericHistoryValuesAreMaskedInsteadOfRejectingTheWholeConversation() throws Exception {
		JsonNode request = mapper.readTree("""
				{"model":"m","messages":[{"role":"assistant","content":"","tool_calls":[{"id":"c1","type":"function",
				"function":{"name":"read","arguments":"{\\"phone\\":13800138000,\\"since\\":1730000000001,\\"page\\":2}"}}]},
				{"role":"tool","tool_call_id":"c1","content":"ok"},{"role":"user","content":"继续"}]}""");
		try (var session = new GatewayMaskingSession(mapper, policy(1L), "r")) {
			JsonNode arguments = mapper.readTree(session.mask(request).path("messages").get(0).path("tool_calls").get(0)
				.path("function").path("arguments").asText());
			assertThat(arguments.path("phone").asText()).matches("PIGX_PHONE_[a-f0-9]{16}");
			assertThat(arguments.path("since").asLong()).isEqualTo(1730000000001L);
			assertThat(arguments.path("page").asInt()).isEqualTo(2);
		}
	}

	@Test
	void asciiCustomWordsMatchWholeWordsOnly() throws Exception {
		JsonNode request = mapper.readTree("""
				{"model":"m","tools":[{"type":"function","function":{"name":"update_file","parameters":{"type":"object"}}}],
				"messages":[{"role":"user","content":"pd 项目的 updated 字段，以及pd计划"}]}""");
		try (var session = new GatewayMaskingSession(mapper, new GatewayMaskingPolicy(1L, 10L, true, List.of("pd")), "r")) {
			assertThat(session.mask(request).path("messages").get(0).path("content").asText())
				.matches("PIGX_CUSTOM_[a-f0-9]{16} 项目的 updated 字段，以及PIGX_CUSTOM_[a-f0-9]{16}计划");
		}
	}

	@Test
	void largeRequestWithFullWordListStaysWithinBudget() {
		var words = new java.util.ArrayList<String>();
		for (int i = 0; i < 200; i++) words.add("内部项目代号" + i);
		String text = "普通业务文本，联系电话 13800138000，邮箱 user@example.test。".repeat(2500);
		var request = mapper.createObjectNode().put("model", "m");
		request.putArray("messages").addObject().put("role", "user").put("content", text);
		try (var session = new GatewayMaskingSession(mapper, new GatewayMaskingPolicy(1L, 10L, true, words), "r")) {
			assertThat(session.mask(request).path("messages").get(0).path("content").asText()).doesNotContain("13800138000");
		}
	}

	private JsonNode mask(Long tenantId, String content) {
		var request = mapper.createObjectNode().put("model", "m");
		request.putArray("messages").addObject().put("role", "user").put("content", content);
		try (var session = new GatewayMaskingSession(mapper, policy(tenantId), "r")) {
			return session.mask(request);
		}
	}

	private static GatewayMaskingPolicy policy(Long tenantId) {
		return new GatewayMaskingPolicy(tenantId, 10L, true, List.of());
	}

}
