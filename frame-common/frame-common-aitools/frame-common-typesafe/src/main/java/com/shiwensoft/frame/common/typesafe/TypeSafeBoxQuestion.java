/*
 * Adapted from LangChain4j 1.22.0-beta32 and PR #6754 (0501981).
 * Copyright LangChain4j contributors. Licensed under Apache License 2.0.
 * See src/main/resources/META-INF/LICENSE and NOTICE in this module.
 */
package com.shiwensoft.frame.common.typesafe;

import static dev.langchain4j.internal.ValidationUtils.ensureNotBlank;

import dev.langchain4j.Experimental;
import dev.langchain4j.model.decision.request.Question;
import java.util.Objects;

/**
 * A TypeSafe <a href="https://docs.typesafe.ai/go/box">Box</a> question: where something
 * is in an image of the input, answered with a {@link TypeSafeBoxAnswer}. <pre>{@code
 * DecisionRequest request = DecisionRequest.builder()
 *         .inputFields(Map.of("photo", ImageContent.from(base64Image, "image/jpeg")))
 *         .question("mug_visible", YesNoQuestion.from("Is there a coffee mug in `photo`?"))
 *         .question("mug", TypeSafeBoxQuestion.of("the coffee mug in `photo`"))
 *         .build();
 *
 * TypeSafeBoxAnswer mug = decisionModel.decide(request).answer("mug", TypeSafeBoxAnswer.class);
 * }</pre> The answer is always a box, even when the target is not in the image, so ask a
 * {@code YesNoQuestion} in the same request when the target may be absent.
 * <p>
 * Box questions are an experimental feature of the TypeSafe API, and need Jev 1.14 or
 * later.
 *
 * @since 6.4.1
 */
@Experimental
public final class TypeSafeBoxQuestion implements Question {

	private final String text;

	private TypeSafeBoxQuestion(String text) {
		this.text = ensureNotBlank(text, "text");
	}

	/**
	 * 返回需要定位的对象及图片字段描述。
	 * @return 非空的问题文本
	 */
	@Override
	public String text() {
		return text;
	}

	/**
	 * 创建定位图片中目标对象的 Box 问题。
	 * @param text 非空白的对象与图片描述，例如 the coffee mug in photo
	 * @return 不可变的 Box 问题
	 * @throws IllegalArgumentException text 为 null 或空白时
	 */
	public static TypeSafeBoxQuestion of(String text) {
		return new TypeSafeBoxQuestion(text);
	}

	/** {@inheritDoc} */
	@Override
	public boolean equals(Object o) {
		if (this == o)
			return true;
		if (!(o instanceof TypeSafeBoxQuestion that))
			return false;
		return Objects.equals(text, that.text);
	}

	/** {@inheritDoc} */
	@Override
	public int hashCode() {
		return Objects.hash(text);
	}

	/** {@inheritDoc} */
	@Override
	public String toString() {
		return "TypeSafeBoxQuestion{text='" + text + "'}";
	}

}
