package com.shiwensoft.frame.aigc.support.proxy;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link SeedreamImageProfile} 能力档案测试。
 *
 * @author frame
 * @date 2026/08/18
 */
class SeedreamImageProfileTests {

	@Test
	void readsOnlyAnExplicitSupportedProfile() {
		assertThat(SeedreamImageProfile.fromExtData("{\"image\":{\"profile\":\"seedream-5.0-pro\"}}"))
				.contains(SeedreamImageProfile.SEEDREAM_5_PRO);
		assertThat(SeedreamImageProfile.fromExtData("{\"image\":{\"profile\":\"future-model\"}}"))
				.isEmpty();
		assertThat(SeedreamImageProfile.fromExtData("not-json")).isEmpty();
		assertThat(SeedreamImageProfile.fromExtData("[]")).isEmpty();
	}

	@Test
	void doesNotPublishSizeWhitelist() {
		assertThat(SeedreamImageProfile.SEEDREAM_5_PRO.sizes()).isEmpty();
		assertThat(SeedreamImageProfile.SEEDREAM_5_PRO.defaultSize()).isEmpty();
	}

}
