/*
 * Adapted from LangChain4j 1.22.0-beta32 and PR #6754 (0501981).
 * Copyright LangChain4j contributors. Licensed under Apache License 2.0.
 * See src/main/resources/META-INF/LICENSE and NOTICE in this module.
 */
package com.shiwensoft.frame.common.typesafe.internal;

import dev.langchain4j.Internal;
import dev.langchain4j.model.typesafe.internal.TypeSafeQuestion;
import java.util.Map;

/** 包含图片资源的 System One 请求 DTO，由 mapper 创建并由客户端序列化。 */
@Internal
public class TypeSafeRequest {

	/** 按资源引用索引的图片数据；无图片时为 null，不发送此字段。 */
	@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
	public Map<String, Map<String, String>> assets;

	/** 非空模型名。 */
	public String model;

	/** 文本或命名字段输入，图片已经替换为资源引用。 */
	public Object state;

	/** 按请求顺序索引的问题，不为 null。 */
	public Map<String, TypeSafeQuestion> questions;

}
