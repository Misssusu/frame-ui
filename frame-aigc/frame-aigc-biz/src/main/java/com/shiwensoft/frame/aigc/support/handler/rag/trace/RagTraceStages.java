package com.shiwensoft.frame.aigc.support.handler.rag.trace;

/**
 * RAG 溯源阶段编码。
 */
public interface RagTraceStages {

	/** 本次请求实际生效的知识库配置。 */
	String CONFIG = "CONFIG";

	/** 用户问题向量化。 */
	String QUERY_EMBEDDING = "QUERY_EMBEDDING";

	/** 标准问答候选检索。 */
	String STANDARD_RETRIEVAL = "STANDARD_RETRIEVAL";

	/** 标准问答结果选择。 */
	String STANDARD_ANSWER = "STANDARD_ANSWER";

	/** 使用原始问题执行的主向量检索。 */
	String PRIMARY_RETRIEVAL = "PRIMARY_RETRIEVAL";

	/** 基于知识库术语词典扩展查询。 */
	String SYNONYM_EXPANSION = "SYNONYM_EXPANSION";

	/** 使用同义词变体执行的补充召回。 */
	String SYNONYM_RETRIEVAL = "SYNONYM_RETRIEVAL";

	/** 合并候选并按候选标识去重。 */
	String MERGE_DEDUP = "MERGE_DEDUP";

	/** 默认决策模型对召回切片执行证据与风险过滤。 */
	String RAG_DECISION = "RAG_DECISION";

	/** 使用重排模型调整候选顺序。 */
	String RERANK = "RERANK";

	/** 基于候选切片的大模型回答生成。 */
	String LLM_GENERATION = "LLM_GENERATION";

	/** 知识库无召回时的联网搜索兜底。 */
	String WEB_SEARCH_FALLBACK = "WEB_SEARCH_FALLBACK";

}
