package com.shiwensoft.frame.aigc.support.util;

import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.constant.TemplateTypeEnum;
import com.shiwensoft.frame.aigc.entity.AiPromptTemplateEntity;
import com.shiwensoft.frame.aigc.service.AiPromptTemplateService;
import com.shiwensoft.frame.aigc.support.aippt.AipptPromptContract;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PromptBuilderAipptContractTests {

	@Test
	void rejectsStaleDatabaseSlidesTemplateAtRuntime() {
		AiPromptTemplateService service = mock(AiPromptTemplateService.class);
		AiPromptTemplateEntity template = new AiPromptTemplateEntity();
		template.setTemplateType(TemplateTypeEnum.STRING_TEMPLATE.getCode());
		template.setContent("{outline}\n{language}\n{contentStyle}\n{contentPageCount}\n{jsonSchema}");
		when(service.getByCode(PromptCodeConstants.AIPPT_SLIDES)).thenReturn(template);
		PromptBuilder builder = new PromptBuilder(service, new AipptPromptContract());

		assertThatThrownBy(() -> builder.doRender(PromptCodeConstants.AIPPT_SLIDES, Map.of(
				"outline", "大纲", "pageIndex", 1, "pageTitle", "标题", "language", "zh-CN",
				"contentStyle", "GENERAL", "jsonSchema", "{}")))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("pageIndex")
			.hasMessageContaining("pageTitle");
	}

}
