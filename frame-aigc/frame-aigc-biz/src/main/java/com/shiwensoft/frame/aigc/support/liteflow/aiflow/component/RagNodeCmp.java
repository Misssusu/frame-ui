package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallDTO;
import com.shiwensoft.frame.aigc.dto.AiSliceReCallRequestDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.service.AiSliceService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.NodeCompletion;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiRagNode;
import com.shiwensoft.frame.aigc.support.rule.VectorChatRule;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * 知识库检索增强生成节点 LiteFlow 组件
 * <p>
 * 支持知识库检索和基于检索结果的智能回答生成
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.RAG)
public class RagNodeCmp extends AbstractAiFlowNodeComponent {

	private final VectorChatRule vectorChat;

	private final AiSliceService aiSliceService;

	@Override
	protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) {
		AiRagNode ragParams = validateRagConfig(node);
		Dict variables = getInputVariables(node, context);
		String prompt = processPromptTemplate(ragParams.getPrompt(), variables);

		if (YesNoEnum.YES.getCode().equals(ragParams.getOnlyRecall())) {
			return processRecallOnly(context, ragParams, prompt, false);
		}

		boolean isStreamTarget = context.getStreamingTargets().contains(node.getId());
		if (isStreamTarget) {
			long startTime = System.currentTimeMillis();
			buildRagStreamFlux(ragParams, prompt, context, node, startTime);
			return Dict.create()
				.set(FlowConstant.CONTENT, FlowConstant.STREAM_PLACEHOLDER)
				.set(FlowConstant.RESULT, FlowConstant.STREAM_PLACEHOLDER)
				.set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
		}
		return doRagBlocking(ragParams, prompt, context);
	}

	/**
	 * 验证 RAG 节点配置
	 */
	private AiRagNode validateRagConfig(AiNodeDefinition node) {
		AiRagNode ragParams = node.getRagParams();
		if (ragParams == null || ragParams.getPrompt() == null) {
			throw FlowException.invalidParam("知识库节点配置无效");
		}
		List<Long> ids = Objects.nonNull(ragParams.getDatasetIds()) ? ragParams.getDatasetIds()
				: Objects.isNull(ragParams.getDatasetId()) ? List.of() : List.of(ragParams.getDatasetId());
		if (ids.isEmpty() || ids.stream().anyMatch(id -> Objects.isNull(id) || id <= 0)) {
			throw FlowException.invalidParam("请选择有效的知识库");
		}
		return ragParams;
	}

	/**
	 * 处理提示模板，替换变量
	 */
	private String processPromptTemplate(String promptTemplate, Dict variables) {
		return FreeMarkerKit.render(promptTemplate, variables);
	}

	/**
	 * 构建聊天消息 DTO
	 */
	private ChatMessageDTO buildChatMessageDTO(AiRagNode ragParams, String prompt, AiFlowContext context) {
		ChatMessageDTO chatMessageDTO = new ChatMessageDTO();
		List<Long> ids = ragParams.getDatasetIds();
		if (Objects.nonNull(ids) && ids.stream().distinct().count() > 1) {
			chatMessageDTO.setDatasetIds(ids.stream().distinct().toList());
		}
		else {
			chatMessageDTO.setDatasetId(Objects.isNull(ids) ? ragParams.getDatasetId() : ids.get(0));
		}
		chatMessageDTO.setContent(prompt);
		chatMessageDTO.setConversationId(AiFlowNodeConstants.RAG + context.getConversationId());
		return chatMessageDTO;
	}

	/**
	 * 处理仅召回模式
	 */
	private Dict processRecallOnly(AiFlowContext context, AiRagNode ragParams, String prompt, boolean isStream) {
		AiSliceReCallRequestDTO requestDTO = new AiSliceReCallRequestDTO();
		List<Long> ids = ragParams.getDatasetIds();
		requestDTO.setDatasetId(Objects.isNull(ids) ? ragParams.getDatasetId() : ids.get(0));
		requestDTO.setContent(prompt);
		List<AiSliceReCallDTO> recall = Objects.nonNull(ids) && ids.stream().distinct().count() > 1
				? vectorChat.recallMultipleDatasets(buildChatMessageDTO(ragParams, prompt, context)).block()
				: aiSliceService.recall(requestDTO);

		return Dict.create()
			.set(FlowConstant.RESULT, isStream
					? recall.stream().map(AiSliceReCallDTO::getContent).collect(Collectors.joining(StrUtil.CRLF))
					: recall)
			.set(FlowConstant.RAG_SEARCHED,
					CollUtil.isNotEmpty(recall) ? YesNoEnum.YES.getCode() : YesNoEnum.NO.getCode())
			.set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
	}

	/**
	 * 处理流式 RAG 请求
	 */
	private Flux<String> buildRagStreamFlux(AiRagNode ragParams, String prompt, AiFlowContext context,
			AiNodeDefinition node, long startTime) {
		ChatMessageDTO chatMessageDTO = buildChatMessageDTO(ragParams, prompt, context);
		Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
		Flux<String> flux = sink.asFlux();
		context.registerStreamSource(node.getId(), flux);
		StringBuilder builder = new StringBuilder();
		AtomicBoolean hasExtLinks = new AtomicBoolean(false);

		vectorChat.process(chatMessageDTO).doOnNext(result -> {
			if (StrUtil.isNotBlank(result.getMessage())) {
				builder.append(result.getMessage());
				sink.tryEmitNext(result.getMessage());
			}
			if (result.getExtLinks() != null && !result.getExtLinks().isEmpty()) {
				hasExtLinks.set(true);
			}
		}).doOnComplete(() -> {
			long duration = System.currentTimeMillis() - startTime;
			Dict output = buildRagOutput(builder.toString(), hasExtLinks.get());
			context.getStreamCompletions().get(node.getId()).complete(new NodeCompletion(node, null, duration, output));
			sink.tryEmitComplete();
		}).doOnError(throwable -> {
			log.error("RAG流式处理出现错误", throwable);
			context.failStreamingNode(node.getId(), throwable);
			context.getStreamCompletions().get(node.getId()).completeExceptionally(throwable);
			sink.tryEmitError(throwable);
		}).subscribe();
		return flux;
	}

	private Dict doRagBlocking(AiRagNode ragParams, String prompt, AiFlowContext context) {
		ChatMessageDTO chatMessageDTO = buildChatMessageDTO(ragParams, prompt, context);
		StringBuilder builder = new StringBuilder();
		AtomicBoolean hasExtLinks = new AtomicBoolean(false);
		vectorChat.process(chatMessageDTO).doOnNext(result -> {
			if (StrUtil.isNotBlank(result.getMessage())) {
				builder.append(result.getMessage());
			}
			if (result.getExtLinks() != null && !result.getExtLinks().isEmpty()) {
				hasExtLinks.set(true);
			}
		}).blockLast();
		return buildRagOutput(builder.toString(), hasExtLinks.get());
	}

	private Dict buildRagOutput(String result, boolean hasExtLinks) {
		return Dict.create()
			.set(FlowConstant.RESULT, result)
			.set(FlowConstant.CONTENT, result)
			.set(FlowConstant.RAG_SEARCHED, hasExtLinks ? YesNoEnum.YES.getCode() : YesNoEnum.NO.getCode())
			.set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
	}

}
