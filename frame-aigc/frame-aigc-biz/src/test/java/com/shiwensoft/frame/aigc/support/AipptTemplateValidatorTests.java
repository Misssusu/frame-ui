package com.shiwensoft.frame.aigc.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.support.aippt.AipptResourceValidator;
import com.shiwensoft.frame.aigc.support.aippt.AipptTemplateValidator;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AipptTemplateValidatorTests {

	private final AipptTemplateValidator validator = new AipptTemplateValidator(new ObjectMapper(),
			new AipptResourceValidator());

	@Test
	void acceptsAllBuiltInV2Templates() throws Exception {
		Map<String, String> expectedChecksums = Map.of(
				"ppt-template-frame-business-blue.json", "6d1b3204be94c06f1bf9457e1ab3f5478a65757445a3c9d64135b2d7668a77c0",
				"ppt-template-performance-review-blue.json", "904f35224e709c8b47dfd846e74e574d36001a987f75b7b8ae44542895b44828",
				"ppt-template-national-day-party-building.json", "c8314930ce38eb0ab847de7c6c30f3f33970c846e009bc9f3242cdbd1d018b35");
		for (String filename : List.of("ppt-template-frame-business-blue.json",
				"ppt-template-performance-review-blue.json", "ppt-template-national-day-party-building.json")) {
			ClassPathResource template = new ClassPathResource("static/aippt/templates/" + filename);
			ClassPathResource cover = new ClassPathResource("static/aippt/templates/" + filename.replace(".json", ".jpg"));
			assertThat(template.exists()).isTrue();
			assertThat(cover.exists()).isTrue();
			var result = validator.validate(template.getInputStream().readAllBytes());
			assertThat(result.checksum()).isEqualTo(expectedChecksums.get(filename));
			assertThat(result.manifest().getSchemaVersion()).isEqualTo(2);
			assertThat(result.manifest().getLayouts()).hasSize(9);
			assertThat(result.manifest().getLayouts()).anySatisfy(layout -> {
				assertThat(layout.getVariant()).isEqualTo("VISUAL");
				assertThat(layout.getCapacity()).isZero();
			});
		}
	}

	@Test
	void rejectsV1TemplateInsteadOfDowngradingIt() {
		byte[] v1 = "{\"schemaVersion\":1,\"width\":1000,\"height\":562.5,\"palette\":{},\"layouts\":[]}".getBytes();

		assertThatThrownBy(() -> validator.validate(v1))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("schemaVersion 必须为2");
	}

}
