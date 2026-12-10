package com.shiwensoft.frame.aigc.support.proxy;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link OpenAiImageProfile} 能力档案测试。
 *
 * @author frame
 * @date 2026/08/19
 */
class OpenAiImageProfileTests {

	@Test
	void resolvesGenericOpenAiImageProfileWithoutModelSpecificConfiguration() {
		assertThat(OpenAiImageProfile.fromExtData(null)).contains(OpenAiImageProfile.OPENAI_IMAGE_V1);
		assertThat(OpenAiImageProfile.fromExtData("{\"image\":{\"sizes\":[\"1024x1024\"]}}"))
				.contains(OpenAiImageProfile.OPENAI_IMAGE_V1);
		assertThat(OpenAiImageProfile.fromExtData("{\"image\":{\"profile\":\"gpt-image-2\"}}"))
				.contains(OpenAiImageProfile.GPT_IMAGE_2);
		assertThat(OpenAiImageProfile.fromExtData("{\"image\":{\"profile\":\"gpt-image-future\"}}"))
				.isEmpty();
		assertThat(OpenAiImageProfile.fromExtData("not-json")).isEmpty();
	}

	@Test
	void exposesFirstPhaseCapabilities() {
		OpenAiImageProfile profile = OpenAiImageProfile.GPT_IMAGE_2;

		assertThat(profile.protocol()).isEqualTo(ImageProxyProtocol.OPENAI_IMAGE);
		assertThat(profile.maxReferenceImages()).isEqualTo(16);
		assertThat(profile.sizes()).isEmpty();
		assertThat(profile.outputFormats()).containsExactly("jpeg", "png");
	}

}
