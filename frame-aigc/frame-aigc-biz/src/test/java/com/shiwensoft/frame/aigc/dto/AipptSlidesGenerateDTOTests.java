package com.shiwensoft.frame.aigc.dto;

import com.shiwensoft.frame.aigc.support.aippt.AipptOutlineParser;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AipptSlidesGenerateDTOTests {

	private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

	@Test
	void templateVersionIsRequiredAndPositive() {
		AipptSlidesGenerateDTO dto = validDto();
		assertThat(validator.validate(dto)).isEmpty();

		dto.setTemplateVersion(null);
		assertThat(validator.validate(dto)).anyMatch(violation -> violation.getMessage().contains("模板版本不能为空"));

		dto.setTemplateVersion(0);
		assertThat(validator.validate(dto)).anyMatch(violation -> violation.getMessage().contains("模板版本必须为正数"));
	}

	private AipptSlidesGenerateDTO validDto() {
		AipptSlidesGenerateDTO dto = new AipptSlidesGenerateDTO();
		dto.setProjectId(10L);
		dto.setOutline(new AipptOutlineParser().parse(markdown(), "标题", null, "感谢观看"));
		dto.setTemplateId(20L);
		dto.setTemplateVersion(3);
		dto.setModelName("model-a");
		return dto;
	}

	private String markdown() {
		StringBuilder builder = new StringBuilder("## 章节\n");
		for (int index = 1; index <= 4; index++) {
			builder.append("### 页面").append(index).append("\n- 要点\n");
		}
		return builder.toString();
	}

}
