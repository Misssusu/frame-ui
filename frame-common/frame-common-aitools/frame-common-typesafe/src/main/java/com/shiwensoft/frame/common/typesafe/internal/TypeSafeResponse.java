/*
 * Adapted from LangChain4j 1.22.0-beta32 and PR #6754 (0501981).
 * Copyright LangChain4j contributors. Licensed under Apache License 2.0.
 * See src/main/resources/META-INF/LICENSE and NOTICE in this module.
 */
package com.shiwensoft.frame.common.typesafe.internal;

import dev.langchain4j.Internal;
import dev.langchain4j.model.typesafe.internal.TypeSafeUsage;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
/** System One 响应 DTO，由客户端反序列化，交由 mapper 验证答案。 */
@Internal
public class TypeSafeResponse {

	/** 服务返回的模型名，可为 null。 */
	public String model;

	/** 按问题名索引的答案，可为 null；mapper 会拒绝缺失的必需答案。 */
	public Map<String, TypeSafeAnswer> answers;

	/** 可选 token 用量，服务未报告时为 null。 */
	public TypeSafeUsage usage;

}
