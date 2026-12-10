package com.shiwensoft.frame.common.sensitive.core;

/**
 * @author frame
 * @date 2024/6/27
 */
@FunctionalInterface
public interface SensitiveStrategyFunction<T, U, R> {

    R apply(T t, U u);
}
