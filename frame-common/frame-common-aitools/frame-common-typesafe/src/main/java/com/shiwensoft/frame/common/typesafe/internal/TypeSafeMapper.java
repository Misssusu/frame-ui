/*
 * Adapted from LangChain4j 1.22.0-beta32 and PR #6754 (0501981).
 * Copyright LangChain4j contributors. Licensed under Apache License 2.0.
 * See src/main/resources/META-INF/LICENSE and NOTICE in this module.
 */
package com.shiwensoft.frame.common.typesafe.internal;

import static dev.langchain4j.internal.Utils.getOrDefault;
import static dev.langchain4j.internal.Utils.isNullOrBlank;

import dev.langchain4j.Internal;
import dev.langchain4j.model.typesafe.internal.TypeSafeQuestion;
import dev.langchain4j.exception.InvalidDecisionResponseException;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.exception.UnsupportedFeatureException;
import dev.langchain4j.model.decision.request.DecisionRequest;
import dev.langchain4j.model.decision.request.DecisionInput;
import dev.langchain4j.model.decision.request.TextInput;
import dev.langchain4j.model.decision.request.FieldsInput;
import dev.langchain4j.model.decision.request.ContentsInput;
import dev.langchain4j.model.decision.request.Question;
import dev.langchain4j.model.decision.response.DecisionAnswer;
import dev.langchain4j.model.decision.response.DecisionResponse;
import dev.langchain4j.model.output.TokenUsage;
import java.util.Objects;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import dev.langchain4j.data.image.Image;
import dev.langchain4j.data.message.ImageContent;
import com.shiwensoft.frame.common.typesafe.TypeSafeBoxQuestion;
import com.shiwensoft.frame.common.typesafe.TypeSafeBoxAnswer;

/**
 * Maps {@link DecisionRequest}s to the System One request format and System One responses
 * to {@link DecisionResponse}s.
 */
@Internal
public final class TypeSafeMapper {

	private static final double PROBABILITY_TOLERANCE = 1e-6;

	// unlikely to appear in text, since the server replaces every occurrence with the
	// image
	private static final String IMAGE_REFERENCE_PREFIX = "{{langchain4j-image-";

	private static final Map<String, String> IMAGE_FORMATS = Map.of("image/png", "png", "image/jpeg", "jpeg",
			"image/jpg", "jpg");

	private TypeSafeMapper() {
	}

	/**
	 * 将图片转换为资源引用，并委托官方 mapper 转换标准问题；仅 Box 问题在本地转换。
	 * @param request 已合并模型默认参数的非 null 决策请求
	 * @return 包含 state、可选 assets 与按原顺序排列问题的协议请求
	 * @throws IllegalArgumentException 模型名未设置时
	 * @throws UnsupportedFeatureException 图片格式、URL 输入或问题类型不支持时
	 */
	@SuppressWarnings("unchecked")
	public static TypeSafeRequest toTypeSafeRequest(DecisionRequest request) {
		if (isNullOrBlank(request.modelName())) {
			throw new IllegalArgumentException("The model name must be set, either with "
					+ "TypeSafeDecisionModel.builder().modelName(...) or on the request with "
					+ "DecisionRequestParameters.builder().modelName(...)");
		}
		TypeSafeRequest typeSafeRequest = new TypeSafeRequest();
		typeSafeRequest.model = request.modelName();
		Map<String, Map<String, String>> assets = new LinkedHashMap<>();
		typeSafeRequest.state = state(request.input(), assets);
		typeSafeRequest.assets = assets.isEmpty() ? null : assets;
		typeSafeRequest.questions = new LinkedHashMap<>();
		Map<String, Question> standard = standardQuestions(request);
		Map<String, TypeSafeQuestion> mapped = Map.of();
		if (!standard.isEmpty()) {
			DecisionRequest.Builder builder = request.toBuilder().questions(standard);
			if (typeSafeRequest.state instanceof String text) {
				// 内容列表允许空文本，保留该契约，避免字符串入参的非空白校验。
				builder.inputContents(List.of(TextContent.from(text)));
			}
			else {
				// DecisionRequest 校验了顶层字段键为 String；state() 保留这些键。
				builder.inputFields((Map<String, ?>) typeSafeRequest.state);
			}
			mapped = dev.langchain4j.model.typesafe.internal.TypeSafeMapper
				.toTypeSafeRequest(builder.build()).questions;
		}
		for (Map.Entry<String, Question> entry : request.questions().entrySet()) {
			TypeSafeQuestion question;
			if (entry.getValue() instanceof TypeSafeBoxQuestion) {
				question = new TypeSafeQuestion();
				question.type = "box";
				question.instructions = entry.getValue().text();
			}
			else {
				question = mapped.get(entry.getKey());
			}
			typeSafeRequest.questions.put(entry.getKey(), question);
		}
		return typeSafeRequest;
	}

	private static Object state(DecisionInput input, Map<String, Map<String, String>> assets) {
		if (input instanceof TextInput text) {
			return text.text();
		}
		if (input instanceof FieldsInput fields) {
			Map<String, ?> map = fields.fields();
			Map<Object, Object> state = new LinkedHashMap<>();
			map.forEach((name, value) -> state.put(name,
					value instanceof Content
							|| value instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Content
									? text(value instanceof Content ? List.of(value) : (List<?>) value, assets)
									: value));
			return state;
		}
		if (input instanceof ContentsInput contents) {
			return text(contents.contents(), assets);
		}
		throw new UnsupportedFeatureException("TypeSafe image adapter does not support " + input.type() + " input");
	}

	private static String text(List<?> contents, Map<String, Map<String, String>> assets) {
		StringBuilder text = new StringBuilder();
		for (Object content : contents) {
			if (!text.isEmpty()) {
				text.append("\n\n");
			}
			if (content instanceof TextContent textContent) {
				text.append(textContent.text());
			}
			else if (content instanceof ImageContent imageContent) {
				String reference = IMAGE_REFERENCE_PREFIX + (assets.size() + 1) + "}}";
				assets.put(reference, asset(imageContent.image()));
				text.append(reference);
			}
			else {
				throw new UnsupportedFeatureException("TypeSafe supports only text and image input, but the input "
						+ "contains " + ((Content) content).type());
			}
		}
		return text.toString();
	}

	private static Map<String, String> asset(Image image) {
		if (isNullOrBlank(image.base64Data())) {
			throw new UnsupportedFeatureException("TypeSafe supports only images given as base64 data, not as URLs");
		}
		String format = Objects.isNull(image.mimeType()) ? null
				: IMAGE_FORMATS.get(image.mimeType().toLowerCase(Locale.ROOT));
		if (Objects.isNull(format)) {
			throw new UnsupportedFeatureException(
					"TypeSafe supports only PNG and JPEG images, but the input contains " + image.mimeType());
		}
		Map<String, String> asset = new LinkedHashMap<>();
		asset.put("type", "image");
		asset.put("format", format);
		asset.put("data_base64", image.base64Data());
		return asset;
	}

	// 两个方向使用同一标准问题子集，避免把 Box 传给不支持它的官方 mapper。
	private static Map<String, Question> standardQuestions(DecisionRequest request) {
		Map<String, Question> standard = new LinkedHashMap<>();
		request.questions().forEach((name, question) -> {
			if (!(question instanceof TypeSafeBoxQuestion)) {
				standard.put(name, question);
			}
		});
		return standard;
	}

	/**
	 * 委托官方 mapper 解析标准回答，校验 Box 坐标后按请求顺序合并。
	 * @param response 非 null 的协议响应；answers 或 usage 可为 null
	 * @param request 非 null 的原决策请求，决定回答类型与顺序
	 * @return 保留模型名和 token 用量的决策响应
	 * @throws InvalidDecisionResponseException 缺少回答、Box 坐标或概率非法时
	 */
	public static DecisionResponse toDecisionResponse(TypeSafeResponse response, DecisionRequest request) {
		Map<String, TypeSafeAnswer> answers = getOrDefault(response.answers, Map.of());
		DecisionResponse.Builder builder = DecisionResponse.builder().modelName(response.model);
		if (Objects.nonNull(response.usage)) {
			builder.tokenUsage(new TokenUsage(response.usage.inputTokens, response.usage.outputTokens));
		}
		Map<String, Question> standard = standardQuestions(request);
		Map<String, DecisionAnswer> mapped = Map.of();
		if (!standard.isEmpty()) {
			dev.langchain4j.model.typesafe.internal.TypeSafeResponse delegate = new dev.langchain4j.model.typesafe.internal.TypeSafeResponse();
			delegate.model = response.model;
			delegate.usage = response.usage;
			delegate.answers = new LinkedHashMap<>();
			// 扩展答案继承官方 DTO，标准字段不需要再做一套转换。
			standard.keySet().forEach(name -> delegate.answers.put(name, answers.get(name)));
			mapped = dev.langchain4j.model.typesafe.internal.TypeSafeMapper
				.toDecisionResponse(delegate, request.toBuilder().questions(standard).build())
				.answers();
		}
		for (Map.Entry<String, Question> entry : request.questions().entrySet()) {
			String name = entry.getKey();
			if (entry.getValue() instanceof TypeSafeBoxQuestion) {
				builder.answer(name, box(name, required(name, "answer", answers.get(name))));
			}
			else {
				builder.answer(name, mapped.get(name));
			}
		}
		return builder.build();
	}

	private static TypeSafeBoxAnswer box(String name, TypeSafeAnswer answer) {
		if (Objects.nonNull(answer.type) && !answer.type.equals("box")) {
			throw invalid(name, "has type '%s' instead of 'box'", answer.type);
		}
		Map<String, Double> box = required(name, "box", answer.box);
		double top = probability(name, "top edge", box.get("top"));
		double bottom = probability(name, "bottom edge", box.get("bottom"));
		double left = probability(name, "left edge", box.get("left"));
		double right = probability(name, "right edge", box.get("right"));
		if (top > bottom || left > right) {
			throw invalid(name, "has an invalid box: %s", box);
		}
		return TypeSafeBoxAnswer.builder()
			.top(top)
			.bottom(bottom)
			.left(left)
			.right(right)
			.confidence(Objects.isNull(answer.confidence) ? null : probability(name, "confidence", answer.confidence))
			.build();
	}

	private static <T> T required(String name, String field, T value) {
		if (Objects.isNull(value)) {
			throw invalid(name, "has no '%s'", field);
		}
		return value;
	}

	private static double probability(String name, String field, Double value) {
		if (Objects.isNull(value) || value.isNaN() || value < -PROBABILITY_TOLERANCE
				|| value > 1 + PROBABILITY_TOLERANCE) {
			throw invalid(name, "has an invalid %s: %s", field, value);
		}
		return Math.min(1.0, Math.max(0.0, value)); // absorbs rounding errors such as
													// 1.0000000002
	}

	private static InvalidDecisionResponseException invalid(String name, String format, Object... args) {
		return new InvalidDecisionResponseException(
				"The answer to question '%s' %s".formatted(name, format.formatted(args)));
	}

}
