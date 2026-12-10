package com.shiwensoft.frame.aigc.support.proofread;

/**
 * 审校锚点无法定位的原因。
 */
public enum ProofreadAnchorUnresolvedReason {

	/** 模型未返回待定位原文。 */
	MISSING_QUOTE,

	/** 模型返回的内容块不存在。 */
	BLOCK_NOT_FOUND,

	/** 输入文档中存在重复的内容块标识。 */
	DUPLICATE_BLOCK_ID,

	/** 指定原文及上下文在解析范围内没有匹配。 */
	NO_MATCH,

	/** 指定原文及上下文在解析范围内存在多个匹配。 */
	AMBIGUOUS_MATCH

}
