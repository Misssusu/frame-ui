/*
 * Adapted from LangChain4j 1.22.0-beta32 and PR #6754 (0501981).
 * Copyright LangChain4j contributors. Licensed under Apache License 2.0.
 * See src/main/resources/META-INF/LICENSE and NOTICE in this module.
 */
package com.shiwensoft.frame.common.typesafe;

import static dev.langchain4j.internal.ValidationUtils.ensureBetween;
import static dev.langchain4j.internal.ValidationUtils.ensureTrue;

import dev.langchain4j.Experimental;
import dev.langchain4j.model.decision.response.DecisionAnswer;
import java.util.Objects;
import lombok.Getter;
import lombok.experimental.Accessors;

/**
 * The answer to a {@link TypeSafeBoxQuestion}: the smallest box around the target, given
 * as its four edges.
 * <p>
 * Each edge is a fraction of the image's size, measured from the top-left corner:
 * {@link #left()} and {@link #right()} are fractions of the width, {@link #top()} and
 * {@link #bottom()} fractions of the height. To get pixels, multiply them by the image's
 * width or height.
 *
 * @since 6.4.1
 */
@Experimental
@Getter
@Accessors(fluent = true)
public final class TypeSafeBoxAnswer implements DecisionAnswer {

	/**
	 * 上边界，占图像高度的比例，范围 [0,1]。
	 * @return 上边界，占图像高度的比例，范围 [0,1]
	 */
	private final double top;

	/**
	 * 下边界，占图像高度的比例，范围 [0,1]。
	 * @return 下边界，占图像高度的比例，范围 [0,1]
	 */
	private final double bottom;

	/**
	 * 左边界，占图像宽度的比例，范围 [0,1]。
	 * @return 左边界，占图像宽度的比例，范围 [0,1]
	 */
	private final double left;

	/**
	 * 右边界，占图像宽度的比例，范围 [0,1]。
	 * @return 右边界，占图像宽度的比例，范围 [0,1]
	 */
	private final double right;

	/**
	 * 置信度，范围 [0,1]；服务未返回时为 null。
	 * @return 置信度，范围 [0,1]；服务未返回时为 null
	 */
	private final Double confidence;

	private TypeSafeBoxAnswer(Builder builder) {
		this.top = ensureBetween(builder.top, 0, 1, "top");
		this.bottom = ensureBetween(builder.bottom, 0, 1, "bottom");
		this.left = ensureBetween(builder.left, 0, 1, "left");
		this.right = ensureBetween(builder.right, 0, 1, "right");
		ensureTrue(top <= bottom, "top must not be greater than bottom");
		ensureTrue(left <= right, "left must not be greater than right");
		ensureTrue(Objects.isNull(builder.confidence) || Double.isFinite(builder.confidence),
				"confidence must be finite");
		this.confidence = Objects.isNull(builder.confidence) ? null
				: ensureBetween(builder.confidence, 0, 1, "confidence");
	}

	/**
	 * 创建 Box 回答构造器，四条边界必须显式赋值。
	 * @return 新的构造器，confidence 默认 null
	 */
	public static Builder builder() {
		return new Builder();
	}

	/** {@inheritDoc} */
	@Override
	public boolean equals(Object o) {
		if (this == o)
			return true;
		if (!(o instanceof TypeSafeBoxAnswer that))
			return false;
		return Double.compare(top, that.top) == 0 && Double.compare(bottom, that.bottom) == 0
				&& Double.compare(left, that.left) == 0 && Double.compare(right, that.right) == 0
				&& Objects.equals(confidence, that.confidence);
	}

	/** {@inheritDoc} */
	@Override
	public int hashCode() {
		return Objects.hash(top, bottom, left, right, confidence);
	}

	/** {@inheritDoc} */
	@Override
	public String toString() {
		return "TypeSafeBoxAnswer{top=" + top + ", bottom=" + bottom + ", left=" + left + ", right=" + right
				+ ", confidence=" + confidence + '}';
	}

	/** 保存待校验的 Box 值；build() 统一校验必填边界、顺序和可选置信度。 */
	public static final class Builder {

		private Double top;

		private Double bottom;

		private Double left;

		private Double right;

		private Double confidence;

		/**
		 * 设置上边界，在 build() 时校验。
		 * @param top 非 null 的 [0,1] 归一化坐标
		 * @return 当前构造器
		 */
		public Builder top(Double top) {
			this.top = top;
			return this;
		}

		/**
		 * 设置下边界，在 build() 时校验。
		 * @param bottom 非 null 的 [0,1] 归一化坐标
		 * @return 当前构造器
		 */
		public Builder bottom(Double bottom) {
			this.bottom = bottom;
			return this;
		}

		/**
		 * 设置左边界，在 build() 时校验。
		 * @param left 非 null 的 [0,1] 归一化坐标
		 * @return 当前构造器
		 */
		public Builder left(Double left) {
			this.left = left;
			return this;
		}

		/**
		 * 设置右边界，在 build() 时校验。
		 * @param right 非 null 的 [0,1] 归一化坐标
		 * @return 当前构造器
		 */
		public Builder right(Double right) {
			this.right = right;
			return this;
		}

		/**
		 * 设置置信度，在 build() 时校验。
		 * @param confidence 可为 null；非 null 时须为 [0,1] 的有限数值
		 * @return 当前构造器
		 */
		public Builder confidence(Double confidence) {
			this.confidence = confidence;
			return this;
		}

		/**
		 * 创建不可变的 Box 回答。
		 * @return 校验后的回答
		 * @throws IllegalArgumentException 边界缺失、非有限、越界、顺序倒置或置信度非法时
		 */
		public TypeSafeBoxAnswer build() {
			return new TypeSafeBoxAnswer(this);
		}

	}

}
