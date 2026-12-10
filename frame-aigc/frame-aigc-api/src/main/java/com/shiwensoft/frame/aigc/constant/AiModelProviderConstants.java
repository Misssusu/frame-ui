package com.shiwensoft.frame.aigc.constant;

import java.util.Set;

/**
 * AI 模型厂商常量
 *
 * @author frame
 * @date 2026-09-18
 */
public final class AiModelProviderConstants {

	/**
	 * 初始化 SQL 中的内置厂商编码，统一使用小写供忽略大小写比较。 不随厂商名称、排序及凭据修改而变化。
	 */
	public static final Set<String> BUILT_IN_PROVIDERS = Set.of("deepseek", "ark", "aliyun", "chatglm", "siliconflow",
			"kimi", "openai", "ollama", "mineru", "docling", "ppocr", "knowhere", "typesafe",
			"jina", "search");

	private AiModelProviderConstants() {
	}

}
