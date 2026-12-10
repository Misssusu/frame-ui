package com.shiwensoft.frame.aigc.dto;

import com.shiwensoft.frame.aigc.enums.AipptContentStyleEnum;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AipptOutlineGenerateDTOTests {

	private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

	@Test
	void projectIdIsOptionalWithoutProjectVersionContract() {
		AipptOutlineGenerateDTO dto = validDto();
		assertThat(validator.validate(dto)).isEmpty();

		dto.setProjectId(10L);
		assertThat(validator.validate(dto)).isEmpty();
	}

	private AipptOutlineGenerateDTO validDto() {
		AipptOutlineGenerateDTO dto = new AipptOutlineGenerateDTO();
		dto.setTitle("年度计划");
		dto.setEndText("感谢观看");
		dto.setLanguage("zh-CN");
		dto.setContentStyle(AipptContentStyleEnum.WORKPLACE);
		dto.setContentPageCount(8);
		dto.setModelName("model-a");
		return dto;
	}

}
