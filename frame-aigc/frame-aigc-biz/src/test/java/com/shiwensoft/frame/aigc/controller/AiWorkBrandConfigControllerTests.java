package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.dto.AiWorkBrandConfigDTO;
import com.shiwensoft.frame.aigc.mapper.AiWorkBrandConfigMapper;
import com.shiwensoft.frame.aigc.service.impl.AiWorkBrandConfigServiceImpl;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AiWorkBrandConfigControllerTests {

	@Test
	void distinguishesMissingRecordFromSavedEmptyOptionalFields() {
		AiWorkBrandConfigMapper mapper = mock(AiWorkBrandConfigMapper.class);
		AiWorkBrandConfigController controller = new AiWorkBrandConfigController(new AiWorkBrandConfigServiceImpl(mapper));
		assertThat(controller.getConfig().getData()).isNull();
		AiWorkBrandConfigDTO saved = new AiWorkBrandConfigDTO();
		when(mapper.getConfig()).thenReturn(saved);
		assertThat(controller.getConfig().getData()).isSameAs(saved);
		assertThat(saved.getCopyright()).isEmpty();
		try (var factory = Validation.buildDefaultValidatorFactory()) {
			assertThat(factory.getValidator().validate(saved)).isEmpty();
		}
		controller.saveConfig(saved);
		verify(mapper).saveConfig(saved);
	}

	@Test
	void rejectsMalformedUrlsAndUtf16Overflow() {
		AiWorkBrandConfigDTO value = new AiWorkBrandConfigDTO();
		try (var factory = Validation.buildDefaultValidatorFactory()) {
			var validator = factory.getValidator();
			for (String url : new String[] { "https://example.com/%", "https://foo_bar.example/path",
					"javascript:alert(1)" }) {
				value.setTermsUrl(url);
				assertThat(validator.validate(value)).extracting(v -> v.getPropertyPath().toString())
					.contains("urlsValid");
			}
			value.setTermsUrl("https://example.com/terms");
			value.setAppName("😀".repeat(26));
			assertThat(validator.validate(value)).extracting(v -> v.getPropertyPath().toString()).contains("appName");
			value.setAppName("😀".repeat(25));
			value.setLogoLight("/admin/sys-file/oss/file?fileName=brand.png");
			assertThat(validator.validate(value)).isEmpty();
		}
	}

}
