package com.shiwensoft.frame.aigc.support.aippt;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.constant.TemplateTypeEnum;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.entity.AiPromptTemplateEntity;
import org.springframework.ai.template.ValidationMode;
import org.springframework.ai.template.st.StTemplateRenderer;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AI 演示文稿提示词变量契约。
 */
@Component
public class AipptPromptContract {

	private static final StTemplateRenderer TEMPLATE_RENDERER = StTemplateRenderer.builder()
		.validationMode(ValidationMode.NONE)
		.build();

	private static final Map<String, List<String>> REQUIRED_VARIABLES = Map.of(
			PromptCodeConstants.AIPPT_OUTLINE,
			List.of("title", "supplement", "language", "contentStyle", "contentPageCount"),
			PromptCodeConstants.AIPPT_SLIDES,
			List.of("outline", "pageIndex", "pageTitle", "language", "contentStyle", "sourceMaterial"),
			PromptCodeConstants.AIPPT_VISUAL,
			List.of("pageContent", "targetKind", "sourceMaterial"));

	public boolean supports(String code) {
		return REQUIRED_VARIABLES.containsKey(code);
	}

	/**
	 * 校验 PPT 提示词的模板类型和必需变量。普通提示词不受影响。
	 * @param code 提示词编码
	 * @param templateType 模板类型
	 * @param content 模板内容
	 */
	public void validate(String code, String templateType, String content) {
		List<String> required = REQUIRED_VARIABLES.get(code);
		if (required == null) {
			return;
		}
		if (!TemplateTypeEnum.STRING_TEMPLATE.getCode().equals(templateType)) {
			throw new AipptBadRequestException("PPT提示词模板类型必须为STRING_TEMPLATE: " + code);
		}

		Map<String, Object> sentinels = new LinkedHashMap<>();
		required.forEach(variable -> sentinels.put(variable, sentinel(variable)));

		String rendered;
		try {
			rendered = TEMPLATE_RENDERER.apply(content, sentinels);
		}
		catch (RuntimeException exception) {
			throw new AipptBadRequestException("PPT提示词无法解析或渲染[" + code + "]: "
					+ exception.getMessage(), exception);
		}

		List<String> missing = required.stream()
			.filter(variable -> !rendered.contains(String.valueOf(sentinels.get(variable))))
			.toList();
		if (!missing.isEmpty()) {
			throw new AipptBadRequestException(
					"PPT提示词缺少必需变量[" + code + "]: " + String.join(StrUtil.COMMA + StrUtil.SPACE, missing));
		}
	}

	/**
	 * 使用与契约校验相同的 StringTemplate 配置渲染数据库模板。
	 * @param code 业务提示词编码
	 * @param template 数据库提示词
	 * @param variables 渲染变量
	 * @return 渲染结果
	 */
	public String render(String code, AiPromptTemplateEntity template, Map<String, Object> variables) {
		if (template == null) {
			throw new AipptBadRequestException("PPT提示词不存在或未启用: " + code);
		}
		validate(code, template.getTemplateType(), template.getContent());
		try {
			return TEMPLATE_RENDERER.apply(template.getContent(), variables);
		}
		catch (RuntimeException exception) {
			throw new AipptBadRequestException("PPT提示词无法渲染: " + code, exception);
		}
	}

	private String sentinel(String variable) {
		return "__PIGX_AIPPT_REQUIRED_" + variable + "_" + UUID.randomUUID() + "__";
	}

}
