package com.shiwensoft.frame.aigc.support.handler.rag.strategy;

import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallDTO;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallRequestDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import com.shiwensoft.frame.aigc.support.handler.rag.trace.RagTraceContext;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingStore;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

/**
 * 统一RAG策略接口
 * <p>
 * 合并了RAG处理策略和检索策略的功能，提供统一的接口规范 支持两种操作模式： 1. 端到端RAG处理：从查询到最终回答生成 2. 底层向量检索：从查询内容到切片召回
 * </p>
 *
 */
public interface UnifiedRagStrategy {

	/**
	 * 在全部指定知识库中召回，再合并生成一次回答。
	 * <p>
	 * 调用方负责知识库访问授权、ID 去重和文档可见范围解析。默认实现不支持此能力并立即抛出异常。
	 * @param datasets 非 null、非空且元素非 null 的已授权知识库列表，按请求顺序排列；首库控制最终重排及回答配置
	 * @param message 非 null 当前消息，包含本轮问题、会话标识及完整 datasetIds
	 * @param scopes 非 null 的文档可见范围快照，必须覆盖 datasets 中全部 ID，且对应值非 null
	 * @return 支持该能力的实现返回联合回答流，检索或生成失败通过错误流报告
	 * @throws UnsupportedOperationException 默认实现不支持多知识库联合检索时抛出
	 */
	default Flux<AiMessageResultDTO> processMultiDatasetChat(List<AiDatasetEntity> datasets, ChatMessageDTO message,
			Map<Long, DocumentVisibilityScope> scopes) {
		throw new UnsupportedOperationException("该策略不支持多知识库联合检索");
	}

	/**
	 * 在全部指定知识库中联合召回并统一重排，只返回切片，不生成回答。
	 * <p>
	 * 调用方负责整组知识库授权、ID 去重和文档可见范围快照，订阅完成前不得修改参数。 各库使用自己的检索配置；首库提供统一重排配置及最终 TopK，不使用回答兜底文案。
	 * @param datasets 非 null、非空且元素非 null 的已授权知识库列表，ID 已去重，按选择顺序排列； 首库 TopK 必须非 null 且非负
	 * @param message 非 null 的查询消息，content 为待检索问题，datasetIds 为完整的知识库 ID 列表
	 * @param scopes 非 null 的文档可见范围快照，必须覆盖全部知识库 ID，且对应范围非 null
	 * @return 非 null 的响应流，成功时发出一份按最终排序排列的切片列表；无命中时发出空列表；
	 * 检索或结果组装失败通过错误信号报告，不返回部分结果；默认实现以错误信号报告
	 * {@link UnsupportedOperationException}，表示该策略不支持联合召回
	 */
	default Mono<List<AiSliceReCallDTO>> recallMultipleDatasets(List<AiDatasetEntity> datasets, ChatMessageDTO message,
			Map<Long, DocumentVisibilityScope> scopes) {
		return Mono.error(new UnsupportedOperationException("该策略不支持多知识库联合召回"));
	}

	/**
	 * 判断策略是否支持指定的处理类型
	 * @param handlerType RAG处理器类型标识
	 * @return 支持返回true，不支持返回false
	 */
	boolean supports(String handlerType);

	/**
	 * 判断策略是否支持指定的向量存储类型
	 * @param embeddingStore 向量存储实例
	 * @return 支持返回true，不支持返回false
	 */
	default boolean supports(EmbeddingStore<TextSegment> embeddingStore) {
		// 默认支持所有向量存储类型，子类可重写
		return true;
	}

	/**
	 * 执行端到端RAG处理
	 * <p>
	 * 根据用户查询和数据集配置，执行完整的RAG处理流程： 检索 -> 重排序 -> 生成答案
	 * </p>
	 * @param queryEmbedding 用户查询的向量表示
	 * @param dataset 数据集配置信息
	 * @param chatMessageDTO 聊天消息DTO，包含用户问题和上下文
	 * @return 处理结果流，包含生成的回答和相关信息
	 */
	default Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
			ChatMessageDTO chatMessageDTO) {
		throw new UnsupportedOperationException("该策略不支持端到端RAG处理");
	}

	/**
	 * 使用请求开始时固定的文档可见范围执行端到端 RAG 处理。
	 * @param queryEmbedding 用户查询的向量表示
	 * @param dataset 数据集配置信息
	 * @param chatMessageDTO 聊天消息 DTO
	 * @param visibilityScope 文档可见范围快照，不能为空
	 * @return 处理结果流
	 * @throws NullPointerException 当文档可见范围为 {@code null} 时抛出
	 * @throws UnsupportedOperationException 当策略未实现受限文档范围过滤时抛出
	 */
	default Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
			ChatMessageDTO chatMessageDTO, DocumentVisibilityScope visibilityScope) {
		if (visibilityScope.mode() != DocumentVisibilityScope.Mode.UNRESTRICTED) {
			throw new UnsupportedOperationException("该策略未实现文档可见范围过滤");
		}
		return processChat(queryEmbedding, dataset, chatMessageDTO);
	}

	/**
	 * 执行支持实时溯源的端到端 RAG 处理。
	 * <p>
	 * 未适配溯源的策略默认复用原有实现，避免影响其他调用方。
	 * </p>
	 * @param queryEmbedding 用户查询的向量表示
	 * @param dataset 数据集配置信息
	 * @param chatMessageDTO 聊天消息 DTO，包含用户问题和上下文
	 * @param traceContext 当前请求的内存溯源上下文
	 * @return 业务回答结果流；溯源事件由上下文独立输出
	 */
	default Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
			ChatMessageDTO chatMessageDTO, RagTraceContext traceContext) {
		return processChat(queryEmbedding, dataset, chatMessageDTO);
	}

	/**
	 * 使用请求开始时固定的文档可见范围执行带实时溯源的端到端 RAG 处理。
	 * @param queryEmbedding 用户查询的向量表示
	 * @param dataset 数据集配置信息
	 * @param chatMessageDTO 聊天消息 DTO
	 * @param traceContext 当前请求的内存溯源上下文
	 * @param visibilityScope 文档可见范围快照，不能为空
	 * @return 业务回答结果流
	 * @throws NullPointerException 当文档可见范围为 {@code null} 时抛出
	 * @throws UnsupportedOperationException 当策略未实现受限文档范围过滤时抛出
	 */
	default Flux<AiMessageResultDTO> processChat(Embedding queryEmbedding, AiDatasetEntity dataset,
			ChatMessageDTO chatMessageDTO, RagTraceContext traceContext, DocumentVisibilityScope visibilityScope) {
		if (visibilityScope.mode() == DocumentVisibilityScope.Mode.UNRESTRICTED) {
			return processChat(queryEmbedding, dataset, chatMessageDTO, traceContext);
		}
		return processChat(queryEmbedding, dataset, chatMessageDTO, visibilityScope);
	}

	/**
	 * 执行知识召回检索
	 * <p>
	 * 根据用户查询内容从知识库中检索相关切片 支持向量检索、全文检索和重排序等多种检索方式
	 * </p>
	 * @param requestDTO 召回请求参数，包含查询内容、TopK等配置
	 * @param dataset 知识库配置信息
	 * @param embeddingStore 向量存储实例
	 * @return 召回的切片列表，包含内容、分数和元数据
	 */
	default List<AiSliceReCallDTO> performRetrieval(AiSliceReCallRequestDTO requestDTO, AiDatasetEntity dataset,
			EmbeddingStore<TextSegment> embeddingStore) {
		throw new UnsupportedOperationException("该策略不支持知识召回检索");
	}

}
