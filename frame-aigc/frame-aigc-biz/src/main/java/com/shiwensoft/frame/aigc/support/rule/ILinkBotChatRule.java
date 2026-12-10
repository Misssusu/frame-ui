package com.shiwensoft.frame.aigc.support.rule;

import cn.hutool.core.bean.BeanUtil;
import com.shiwensoft.frame.aigc.constant.AiChatConstants;
import com.shiwensoft.frame.aigc.constant.EmbedBizTypeEnums;
import com.shiwensoft.frame.aigc.constant.KnowledgeModeEnums;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import com.shiwensoft.frame.aigc.support.handler.rag.RagDocumentVisibilityResolver;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.UnifiedRagStrategy;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.provider.SimpleEmbeddingProvider;
import com.shiwensoft.frame.aigc.support.util.ChatMessageContextHolder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.Nullable;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Objects;

import static com.shiwensoft.frame.aigc.support.provider.SimpleEmbeddingProvider.TEMP_ID;
import static dev.langchain4j.store.embedding.filter.MetadataFilterBuilder.metadataKey;

/**
 * iLink Bot 微信端知识库聊天规则。
 * <p>
 * 复用知识库标准问答和向量检索链路，但在运行时关闭相似问题生成，避免微信端收到无法展示的推荐问题。
 * </p>
 *
 * @author frame
 * @date 2026/06/17
 */
@Slf4j
@Component(AiChatConstants.CHAT_RULE_ILINK_BOT)
public class ILinkBotChatRule implements ChatRule {

	private final AiDatasetService aiDatasetService;

	private final ModelProvider modelProvider;

	private final RagDocumentVisibilityResolver visibilityResolver;

	private final UnifiedRagStrategy standardQuestionAnswerStrategy;

	private final UnifiedRagStrategy vectorRetrievalAugmentedGenerationStrategy;

	/**
	 * 创建 iLink Bot 知识库聊天规则。
	 * @param aiDatasetService 知识库服务
	 * @param modelProvider 模型提供器
	 * @param visibilityResolver 文档可见范围解析器
	 * @param standardQuestionAnswerStrategy 标准问答策略
	 * @param vectorRetrievalAugmentedGenerationStrategy 向量检索增强生成策略
	 */
	public ILinkBotChatRule(AiDatasetService aiDatasetService, ModelProvider modelProvider,
			RagDocumentVisibilityResolver visibilityResolver,
			@Qualifier("standardQuestionAnswerStrategy") UnifiedRagStrategy standardQuestionAnswerStrategy,
			@Qualifier("vectorRetrievalAugmentedGenerationStrategy") UnifiedRagStrategy vectorRetrievalAugmentedGenerationStrategy) {
		this.aiDatasetService = aiDatasetService;
		this.modelProvider = modelProvider;
		this.visibilityResolver = visibilityResolver;
		this.standardQuestionAnswerStrategy = standardQuestionAnswerStrategy;
		this.vectorRetrievalAugmentedGenerationStrategy = vectorRetrievalAugmentedGenerationStrategy;
	}

	/**
	 * 处理 iLink Bot 知识库聊天请求，并将同一份文档可见范围快照传递给全部召回策略。
	 * @param chatMessageDTO 聊天消息，未指定知识库时按语义自动选择
	 * @return 标准问答或向量检索增强生成的响应流
	 */
	@Override
	public Flux<AiMessageResultDTO> process(ChatMessageDTO chatMessageDTO) {
		if (Objects.isNull(chatMessageDTO.getDatasetId())) {
			Flux<AiMessageResultDTO> just = autoChoice(chatMessageDTO);
			if (just != null) {
				return just;
			}
		}

		AiDatasetEntity dataset = aiDatasetService.getById(chatMessageDTO.getDatasetId());
		if (Objects.isNull(dataset)) {
			return Flux.just(new AiMessageResultDTO("知识库不存在或已删除"));
		}

		AiDatasetEntity runtimeDataset = disableSimilarQuestions(dataset);
		List<Long> roleIds = chatMessageDTO.getExtDetails() == null ? null
				: chatMessageDTO.getExtDetails().getRoleIds();
		var subject = Objects.isNull(chatMessageDTO.getExtDetails()) ? null
				: chatMessageDTO.getExtDetails().getVisibilitySubject();
		DocumentVisibilityScope visibilityScope = Objects.nonNull(subject)
				? visibilityResolver.resolveForSubject(runtimeDataset.getId(), subject)
				: Objects.isNull(roleIds) ? visibilityResolver.resolve(runtimeDataset.getId())
						: visibilityResolver.resolve(runtimeDataset.getId(), roleIds);
		DimensionAwareEmbeddingModel embeddingModel = modelProvider
			.getEmbeddingModel(runtimeDataset.getEmbeddingModel());
		Embedding queryEmbedding = embeddingModel.embed(chatMessageDTO.getContent()).content();

		if (YesNoEnum.YES.getCode().equals(runtimeDataset.getStandardFlag())
				|| KnowledgeModeEnums.SERVICE.getMode().equals(runtimeDataset.getKnowledgeMode())) {
			Flux<AiMessageResultDTO> standardResult = standardQuestionAnswerStrategy
				.processChat(queryEmbedding, runtimeDataset, chatMessageDTO, visibilityScope)
				.cache();

			// switchIfEmpty 参数会先求值；用 Flux.defer 延迟创建向量降级流，避免标准问答命中时仍执行检索
			return standardResult.switchIfEmpty(Flux.defer(() -> vectorRetrievalAugmentedGenerationStrategy
				.processChat(queryEmbedding, runtimeDataset, chatMessageDTO, visibilityScope)));
		}

		return vectorRetrievalAugmentedGenerationStrategy.processChat(queryEmbedding, runtimeDataset, chatMessageDTO,
				visibilityScope);
	}

	private AiDatasetEntity disableSimilarQuestions(AiDatasetEntity dataset) {
		if (!YesNoEnum.YES.getCode().equals(dataset.getSimilarQuestionFlag())) {
			return dataset;
		}
		AiDatasetEntity runtimeDataset = BeanUtil.copyProperties(dataset, AiDatasetEntity.class);
		runtimeDataset.setSimilarQuestionFlag(YesNoEnum.NO.getCode());
		return runtimeDataset;
	}

	@Nullable
	private static Flux<AiMessageResultDTO> autoChoice(ChatMessageDTO chatMessageDTO) {
		EmbeddingSearchResult<TextSegment> searchResult = SimpleEmbeddingProvider.search(chatMessageDTO.getContent(),
				metadataKey(EmbedBizTypeEnums.Fields.type).isEqualTo(EmbedBizTypeEnums.DATASET.getType()));

		if (Objects.isNull(searchResult) || searchResult.matches().isEmpty()) {
			return Flux.just(new AiMessageResultDTO("未找到相关知识库，请点击下方+按钮选择目标知识库"));
		}

		Long dataId = searchResult.matches().get(0).embedded().metadata().getLong(TEMP_ID);
		chatMessageDTO.setDatasetId(dataId);
		ChatMessageContextHolder.set(chatMessageDTO);
		return null;
	}

}
