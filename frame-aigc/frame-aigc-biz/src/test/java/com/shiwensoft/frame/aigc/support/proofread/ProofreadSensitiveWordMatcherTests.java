package com.shiwensoft.frame.aigc.support.proofread;

import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.sensitive.util.RemoteSensitiveService;
import com.shiwensoft.frame.common.sensitive.util.SensitiveWordsProperties;
import com.shiwensoft.frame.common.sensitive.word.SensitiveWordCustomizer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class ProofreadSensitiveWordMatcherTests {

	@Test
	void doesNotMatchBuiltInWordsWhenTenantHasNoCustomWords() {
		ProofreadSensitiveWordMatcher matcher = matcher(List.of(), List.of());

		List<String> matches = matcher.findAll("法院 人民币 账单管理 接口技能");

		assertThat(matches).isEmpty();
	}

	@Test
	void matchesTenantCustomDenyWord() {
		ProofreadSensitiveWordMatcher matcher = matcher(List.of("审校禁词"), List.of());

		assertThat(matcher.findAll("这里包含审校禁词")).containsExactly("审校禁词");
	}

	@Test
	void tenantCustomAllowWordOverridesSameDenyWord() {
		ProofreadSensitiveWordMatcher matcher = matcher(List.of("审校禁词"), List.of("审校禁词"));

		assertThat(matcher.findAll("这里包含审校禁词")).isEmpty();
	}

	@Test
	void urlDetectionFollowsSensitiveWordsProperties() {
		SensitiveWordsProperties enabledProperties = new SensitiveWordsProperties();
		enabledProperties.setEnableUrlCheck(true);
		SensitiveWordsProperties disabledProperties = new SensitiveWordsProperties();
		disabledProperties.setEnableUrlCheck(false);
		String url = "https://www.pig4cloud.com";

		assertThat(matcher(List.of(), List.of(), enabledProperties).findAll(url)).isNotEmpty();
		assertThat(matcher(List.of(), List.of(), disabledProperties).findAll(url)).isEmpty();
	}

	@Test
	void numberDetectionFollowsSensitiveWordsProperties() {
		SensitiveWordsProperties enabledProperties = new SensitiveWordsProperties();
		enabledProperties.setEnableNumCheck(true);
		SensitiveWordsProperties disabledProperties = new SensitiveWordsProperties();
		disabledProperties.setEnableNumCheck(false);
		String number = "12345678901234567890";

		assertThat(matcher(List.of(), List.of(), enabledProperties).findAll(number)).isNotEmpty();
		assertThat(matcher(List.of(), List.of(), disabledProperties).findAll(number)).isEmpty();
	}

	@Test
	void reloadsCustomWordsForEachProofreadInvocation() {
		AtomicReference<List<String>> denyWords = new AtomicReference<>(List.of("甲租户词"));
		RemoteSensitiveService remoteSensitiveService = type -> R.ok("0".equals(type) ? denyWords.get() : List.of());
		ProofreadSensitiveWordMatcher matcher = new ProofreadSensitiveWordMatcher(
				new SensitiveWordCustomizer(remoteSensitiveService), new SensitiveWordsProperties());

		assertThat(matcher.findAll("甲租户词 乙租户词")).containsExactly("甲租户词");

		denyWords.set(List.of("乙租户词"));

		assertThat(matcher.findAll("甲租户词 乙租户词")).containsExactly("乙租户词");
	}

	private ProofreadSensitiveWordMatcher matcher(List<String> denyWords, List<String> allowWords) {
		return matcher(denyWords, allowWords, new SensitiveWordsProperties());
	}

	private ProofreadSensitiveWordMatcher matcher(List<String> denyWords, List<String> allowWords,
			SensitiveWordsProperties properties) {
		RemoteSensitiveService remoteSensitiveService = type -> R.ok("0".equals(type) ? denyWords : allowWords);
		SensitiveWordCustomizer customizer = new SensitiveWordCustomizer(remoteSensitiveService);
		return new ProofreadSensitiveWordMatcher(customizer, properties);
	}

}
