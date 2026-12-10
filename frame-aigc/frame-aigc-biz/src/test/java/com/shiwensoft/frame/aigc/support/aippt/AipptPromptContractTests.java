package com.shiwensoft.frame.aigc.support.aippt;

import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.constant.TemplateTypeEnum;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AipptPromptContractTests {

	private final AipptPromptContract contract = new AipptPromptContract();

	@Test
	void slidesContractMatchesSinglePagePromptVariables() {
		String content = "{outline}\n{pageIndex}\n{pageTitle}\n{language}\n{contentStyle}\n{sourceMaterial}";

		assertThatCode(() -> contract.validate(PromptCodeConstants.AIPPT_SLIDES,
				TemplateTypeEnum.STRING_TEMPLATE.getCode(), content)).doesNotThrowAnyException();
	}

	@Test
	void slidesContractRequiresPageIdentityVariables() {
		String content = "{outline}\n{language}\n{contentStyle}";

		assertThatThrownBy(() -> contract.validate(PromptCodeConstants.AIPPT_SLIDES,
				TemplateTypeEnum.STRING_TEMPLATE.getCode(), content))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("pageIndex")
			.hasMessageContaining("pageTitle")
			.hasMessageContaining("sourceMaterial");
	}

}
