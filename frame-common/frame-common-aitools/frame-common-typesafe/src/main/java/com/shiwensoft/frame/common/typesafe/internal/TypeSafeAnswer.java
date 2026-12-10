/*
 * Adapted from LangChain4j 1.22.0-beta32 and PR #6754 (0501981).
 * Copyright LangChain4j contributors. Licensed under Apache License 2.0.
 * See src/main/resources/META-INF/LICENSE and NOTICE in this module.
 */
package com.shiwensoft.frame.common.typesafe.internal;

import dev.langchain4j.Internal;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Map;

/** System One 扩展答案；标准字段继承官方 DTO，仅增加 Box 边界。 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Internal
public class TypeSafeAnswer extends dev.langchain4j.model.typesafe.internal.TypeSafeAnswer {

	/** Box 的 top、bottom、left、right 归一化坐标；非 Box 回答可为 null。 */
	public Map<String, Double> box;

}
