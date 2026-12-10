package com.shiwensoft.frame.aigc.support.rule;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiMcpConfigEntity;
import com.shiwensoft.frame.aigc.mapper.AiMcpConfigMapper;
import com.shiwensoft.frame.aigc.service.AiStreamAssistantService;
import com.shiwensoft.frame.aigc.support.provider.McpChatCancellation;
import com.shiwensoft.frame.aigc.support.provider.McpClientProvider;
import com.shiwensoft.frame.aigc.support.provider.McpClientProvider.McpClientLease;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.TokenStream;
import dev.langchain4j.service.tool.ToolProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.aigc.constant.AiPromptField.systemTime;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.MCP;

/**
 * MCP聊天规则实现
 * <p>
 * 实现基于MCP（Model Context Protocol）的聊天功能。 支持动态加载MCP客户端，通过MCP协议调用外部工具和服务。
 *
 * @author frame
 * @date 2026-03-06
 */
@Slf4j
@Component("mcpChat")
@RequiredArgsConstructor
public class McpChatRule implements ChatRule {

	private final ModelProvider modelProvider;

	private final AiMcpConfigMapper mcpConfigMapper;

	private final McpClientProvider mcpClientProvider;

	private final ChatMemoryProvider chatMemoryProvider;

	/**
	 * 处理MCP聊天请求
	 * <p>
	 * 主要流程： 1. 如果用户未指定MCP，通过向量搜索自动选择 2. 获取MCP配置并创建或获取MCP客户端 3. 使用MCP工具提供者构建助手服务 4.
	 * 使用模板处理用户输入并返回流式响应
	 * @param chatMessageDTO 聊天上下文信息
	 * @return AI响应结果流
	 */
	@Override
	public Flux<AiMessageResultDTO> process(ChatMessageDTO chatMessageDTO) {
		McpChatCancellation cancellation = new McpChatCancellation();
		try {
			return createStream(chatMessageDTO, cancellation);
		}
		catch (RuntimeException ex) {
			cancellation.finish();
			throw ex;
		}
	}

	private Flux<AiMessageResultDTO> createStream(ChatMessageDTO chatMessageDTO, McpChatCancellation cancellation) {
		List<AiMcpConfigEntity> mcpConfigEntityList;
		// 如果用户未提供MCP，则自动选择
		if (Objects.isNull(chatMessageDTO.getExtDetails())
				|| StrUtil.isBlank(chatMessageDTO.getExtDetails().getMcpId())) {
			mcpConfigEntityList = mcpConfigMapper.selectList(Wrappers.<AiMcpConfigEntity>lambdaQuery()
				.eq(AiMcpConfigEntity::getMcpEnabled, YesNoEnum.YES.getCode()));
		}
		else {
			// 如果用户提供了MCP ID（逗号分隔支持多个），只使用其中启用的配置
			List<Long> mcpIds = StrUtil.splitTrim(chatMessageDTO.getExtDetails().getMcpId(), StrUtil.COMMA)
				.stream()
				.map(Long::parseLong)
				.toList();
			mcpConfigEntityList = mcpConfigMapper.selectList(Wrappers.<AiMcpConfigEntity>lambdaQuery()
				.in(AiMcpConfigEntity::getMcpId, mcpIds)
				.eq(AiMcpConfigEntity::getMcpEnabled, YesNoEnum.YES.getCode()));
			if (CollUtil.isEmpty(mcpConfigEntityList)) {
				throw new CheckedException("指定 MCP 配置不存在或不可访问");
			}
		}
		// 通过McpClientProvider获取或创建MCP客户端
		List<McpClient> mcpClientList = new ArrayList<>();
		for (AiMcpConfigEntity mcpConfig : mcpConfigEntityList) {
			if (Objects.isNull(mcpConfig)) {
				continue;
			}
			McpClientLease lease = mcpClientProvider.acquireMcpClient(mcpConfig);
			if (lease != null) {
				cancellation.onClose(lease);
				mcpClientList.add(lease.client());
			}
		}

		// 使用MCP客户端设置工具提供者
		ToolProvider toolProvider = McpToolProvider.builder()
			.mcpClients(mcpClientList)
			.toolWrapper(cancellation::wrap)
			.build();

		// 根据请求的模型名称获取AI模型和助手服务
		Pair<StreamingChatModel, AiStreamAssistantService> servicePair = modelProvider
			.getAiStreamAssistant(chatMessageDTO.getModelName());

		// 使用工具提供者构建助手服务
		AiStreamAssistantService assistant = AiServices.builder(AiStreamAssistantService.class)
			.streamingChatModel(servicePair.getKey())
			.toolProvider(toolProvider)
			.chatMemoryProvider(chatMemoryProvider)
			// 设置工具搜索策略，优先使用MCP工具提供者中的工具
			// .toolSearchStrategy(toolSearchStrategy)
			.build();

		// 使用模板处理聊天并返回响应流
		Map<String, Object> promptData = Map.of("mcpName",
				mcpClientList.stream().map(McpClient::key).collect(Collectors.joining(StrUtil.COMMA)), "inputMessage",
				chatMessageDTO.getContent(), "accessToken", StrUtil.nullToEmpty(SecurityUtils.getToken()), systemTime,
				DateUtil.now());

		TokenStream tokenStream = assistant.chatTokenStream(chatMessageDTO.getConversationId(),
				PromptBuilder.render(MCP, promptData));

		return createResponseFlux(tokenStream, cancellation);
	}

	Flux<AiMessageResultDTO> createResponseFlux(TokenStream tokenStream, McpChatCancellation cancellation) {
		return Flux.create(fluxSink -> {
			fluxSink.onCancel(cancellation::cancel);
			fluxSink.onDispose(() -> {
				if (!cancellation.isTerminated()) {
					cancellation.cancel();
				}
			});
			tokenStream.beforeToolExecution(beforeToolExecution -> {
				log.warn("beforeToolExecution --->");
				AiMessageResultDTO.ToolInfo toolInfo = new AiMessageResultDTO.ToolInfo();
				toolInfo.setName(beforeToolExecution.request().name());
				toolInfo.setParams(beforeToolExecution.request().arguments());
				AiMessageResultDTO aiMessageResultDTO = new AiMessageResultDTO();
				aiMessageResultDTO.setToolInfo(toolInfo);
				fluxSink.next(aiMessageResultDTO);
			}).onPartialResponseWithContext((partialResponse, context) -> {
				cancellation.track(context.streamingHandle());
				fluxSink.next(new AiMessageResultDTO(partialResponse.text()));
			})
				.onPartialThinkingWithContext(
						(partialThinking, context) -> cancellation.track(context.streamingHandle()))
				.onPartialToolCallWithContext(
						(partialToolCall, context) -> cancellation.track(context.streamingHandle()))
				.onCompleteResponse(chatResponse -> {
					cancellation.finish();
					if (!fluxSink.isCancelled()) {
						fluxSink.complete();
					}
				})
				.onError(throwable -> {
					cancellation.finish();
					if (!fluxSink.isCancelled()) {
						fluxSink.error(throwable);
					}
				})
				.start();
		});
	}

}
