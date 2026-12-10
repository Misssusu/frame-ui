package com.shiwensoft.frame.aigc.annotation;

import com.shiwensoft.frame.aigc.constant.AipptConstants;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 校验 AI 演示文稿页数是否为允许值
 *
 * @author pig
 * @date 2026-07-10
 */
@Documented
@Constraint(validatedBy = AipptPageCount.AipptPageCountValidator.class)
@Target({ ElementType.FIELD, ElementType.PARAMETER, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface AipptPageCount {

	/**
	 * 校验失败提示
	 * @return 提示信息
	 */
	String message() default "页数仅支持8、12、16或20页";

	/**
	 * 校验分组
	 * @return 校验分组
	 */
	Class<?>[] groups() default {};

	/**
	 * 约束负载
	 * @return 约束负载
	 */
	Class<? extends Payload>[] payload() default {};

    /**
     * AI 演示文稿页数校验器
     *
     * @author pig
     * @date 2026-07-10
     */
    class AipptPageCountValidator implements ConstraintValidator<AipptPageCount, Integer> {

        @Override
        public boolean isValid(Integer value, ConstraintValidatorContext context) {
            return value == null || AipptConstants.ALLOWED_PAGE_COUNTS.contains(value);
        }

    }
}
