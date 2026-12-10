package com.shiwensoft.frame.aigc.support.handler.core;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.extra.servlet.JakartaServletUtil;
import com.shiwensoft.frame.common.core.util.WebUtils;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.service.FrameUser;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import com.shiwensoft.frame.aigc.dto.AiFlowExecuteDTO;
import com.shiwensoft.frame.aigc.entity.AiBillEntity;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.service.AiBillService;
import com.shiwensoft.frame.aigc.service.AiChatRecordService;
import com.shiwensoft.frame.aigc.support.util.ChatMessageContextHolder;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageType;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.listener.ChatModelErrorContext;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.output.TokenUsage;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.function.Supplier;
import java.util.Objects;
import java.util.stream.Stream;

import static com.shiwensoft.frame.common.core.constant.CommonConstants.TENANT_ID;

/**
 * 聊天模型监听器
 * <p>
 * 实现 LangChain4j 的 ChatModelListener 接口，用于监听和记录 AI 模型的请求和响应。 主要功能包括： 1.
 * 记录用户请求信息（IP、User-Agent、用户名等） 2. 计算和记录 Token 使用量 3. 保存聊天记录和账单信息 4. 处理错误情况
 * </p>
 *
 * @author frame
 * @date 2024/9/26
 * @see <a href="https://docs.langchain4j.dev/tutorials/observability">LLM
 * Observability</a>
 */
@Service
@RequiredArgsConstructor
public class FrameChatModelListener implements ChatModelListener {

	/**
	 * 请求 attributes 中的流程账单标记，异步响应线程据此识别需要记账的流程模型调用
	 */
	private static final String FLOW_BILLING = "aiFlowBilling";

	/**
	 * 当前线程正在发起模型请求的流程执行参数，只在 {@link #withFlowBilling} 范围内有值
	 */
	private static final ThreadLocal<AiFlowExecuteDTO> FLOW_CALL = new ThreadLocal<>();

	/**
	 * 在流程节点的模型调用范围内启用独立账单。
	 * <p>
	 * 范围内同步触发的 {@link #onRequest} 会写入租户、用户、客户端 IP 和流程账单标记； 响应可在其他线程返回，
	 * {@link #onResponse} 通过请求 attributes 取回标记并保存账单，不保存聊天记录。 嵌套调用沿用外层流程参数。
	 * </p>
	 * @param flow 流程执行参数，提供异步线程中的客户端 IP；为 null 时保持原有聊天记账行为
	 * @param call 发起模型请求的调用，必须在当前线程同步发出请求
	 * @param <T> 调用返回值类型
	 * @return 调用的返回值；调用抛出的运行时异常原样抛出
	 */
	public static <T> T withFlowBilling(AiFlowExecuteDTO flow, Supplier<T> call) {
		if (Objects.nonNull(FLOW_CALL.get())) {
			return call.get();
		}
		FLOW_CALL.set(flow);
		try {
			return call.get();
		}
		finally {
			FLOW_CALL.remove();
		}
	}

	/**
	 * 聊天记录服务，使用 @Lazy 注解避免循环依赖
	 */
	@Lazy
	private final AiChatRecordService chatRecordService;

	/**
	 * Token 计数估算器，用于计算输入输出的 Token 数量
	 */
	private final TokenCountEstimator tokenCountEstimator;

	/**
	 * AI 账单服务，用于记录 Token 使用量和费用
	 */
	private final AiBillService aiBillService;

	/**
	 * 请求 LLM 之前的处理逻辑
	 * <p>
	 * 只处理两类请求：带 HTTP 请求和聊天记录 ID 的聊天请求；在 {@link #withFlowBilling} 范围内发起的流程请求。 主要功能：
	 * 1. 记录租户、模型和请求开始时间 2. 记录用户名，未登录且有 HTTP 请求时使用 IP+UA 的 MD5 值 3. 有 HTTP 请求时记录 IP 和
	 * User-Agent，流程异步线程没有 HTTP 请求时使用流程参数中的客户端 IP 4. 流程请求缺少 HTTP 请求或聊天记录 ID 时只打流程账单标记，
	 * 否则写入聊天记录 ID 并处理 Function Calling 相关的上下文清理逻辑
	 * </p>
	 * @param requestContext 请求上下文，处理结果写入其 attributes，供响应和错误回调使用
	 */
	@Override
	public void onRequest(ChatModelRequestContext requestContext) {
		HttpServletRequest request = WebUtils.getRequest();
		AiFlowExecuteDTO flow = FLOW_CALL.get();
		var chatMessage = ChatMessageContextHolder.get();
		Long messageKey = Objects.isNull(chatMessage) ? null : chatMessage.getMessageKey();
		if (Objects.isNull(flow) && (Objects.isNull(request) || Objects.isNull(messageKey))) {
			return;
		}

		var attributes = requestContext.attributes();
		Long tenantId = TenantContextHolder.getTenantId();
		if (Objects.nonNull(tenantId)) {
			attributes.put(TENANT_ID, tenantId);
		}
		FrameUser user = SecurityUtils.getUser();
		if (Objects.nonNull(user)) {
			attributes.put(AiChatRecordEntity.Fields.username, user.getUsername());
		}
		if (Objects.nonNull(request)) {
			String ip = JakartaServletUtil.getClientIP(request);
			String ua = request.getHeader(HttpHeaders.USER_AGENT);
			attributes.put(AiChatRecordEntity.Fields.ip, ip);
			if (Objects.nonNull(ua)) {
				attributes.put(AiChatRecordEntity.Fields.userAgent, ua);
			}
			if (Objects.isNull(user)) {
				attributes.put(AiChatRecordEntity.Fields.username, SecureUtil.md5(ip + ua));
			}
		}
		else if (Objects.nonNull(flow) && Objects.nonNull(flow.getClientIp())) {
			attributes.put(AiChatRecordEntity.Fields.ip, flow.getClientIp());
		}
		attributes.put(AiBillEntity.Fields.model, requestContext.chatRequest().modelName());
		attributes.put("requestStartTime", System.currentTimeMillis());
		if (Objects.nonNull(flow) && (Objects.isNull(messageKey) || Objects.isNull(request))) {
			attributes.put(FLOW_BILLING, true);
			return;
		}
		attributes.put(AiChatRecordEntity.Fields.recordId, messageKey);

		// 如果不是 Function Calling 请求，清除上下文
		// Function Calling 是指 AI 可以调用外部工具/函数的功能
		if (CollUtil.isEmpty(requestContext.chatRequest().toolSpecifications())) {
			ChatMessageContextHolder.clear();
			return;
		}

		// 如果最后一条消息是工具执行结果，说明 Function Calling 已完成，清除上下文
		requestContext.chatRequest().messages().stream().reduce((first, second) -> second).ifPresent(message -> {
			if (message.type().equals(ChatMessageType.TOOL_EXECUTION_RESULT)) {
				ChatMessageContextHolder.clear();
			}
		});
	}

	/**
	 * 处理 LLM 响应的逻辑
	 * <p>
	 * attributes 中既没有聊天记录 ID 也没有流程账单标记时直接返回。 主要功能： 1. 从响应中获取 Token 使用情况 2. 如果模型未返回 Token
	 * 使用信息，则自行计算 3. 保存账单信息（记录 Token 消耗） 4. 存在聊天记录 ID 时保存聊天记录，流程账单只保存账单
	 * </p>
	 * @param responseContext 响应上下文，attributes 由 {@link #onRequest} 写入
	 */
	@Override
	public void onResponse(ChatModelResponseContext responseContext) {

		Long messageKey = MapUtil.getLong(responseContext.attributes(), AiChatRecordEntity.Fields.recordId);
		if (Objects.isNull(messageKey) && !Boolean.TRUE.equals(responseContext.attributes().get(FLOW_BILLING))) {
			return;
		}

		TokenUsage tokenUsage = responseContext.chatResponse().tokenUsage();

		// 部分模型（如 Ollama）不返回 tokenUsage，需要自行计算
		if (Objects.isNull(tokenUsage)) {
			tokenUsage = getTokenUsage(responseContext);
		}

		// 计算使用时长（从请求开始到响应返回的时间）
		Long requestStartTime = MapUtil.getLong(responseContext.attributes(), "requestStartTime");
		if (Objects.nonNull(requestStartTime)) {
			long useTime = System.currentTimeMillis() - requestStartTime;
			responseContext.attributes().put(AiChatRecordEntity.Fields.useTime, useTime);
		}

		aiBillService.saveBill(responseContext.attributes(), tokenUsage);
		if (Objects.nonNull(messageKey)) {
			chatRecordService.saveRecord(responseContext.attributes(), responseContext.chatResponse().aiMessage().text(),
					true);
		}
	}

	/**
	 * 计算 Token 使用情况
	 * <p>
	 * 针对 Ollama 等不返回 tokenUsage 的模型，手动计算输入和输出的 Token 数量。 使用 TokenCountEstimator 来估算文本的
	 * Token 数量。
	 * </p>
	 * @param responseContext 响应上下文
	 * @return Token 使用情况，包含输入和输出的 Token 数量
	 */
	@NotNull
	private TokenUsage getTokenUsage(ChatModelResponseContext responseContext) {
		TokenUsage tokenUsage;
		List<ChatMessage> messages = responseContext.chatRequest().messages();
		int inputTokenCount = messages.stream()
			.flatMap(this::messageTexts)
			.mapToInt(tokenCountEstimator::estimate)
			.sum();

		int outputTokenCount = tokenCountEstimator.estimate(responseContext.chatResponse().aiMessage().text());
		tokenUsage = new TokenUsage(inputTokenCount, outputTokenCount);
		return tokenUsage;
	}

	private Stream<String> messageTexts(ChatMessage message) {
		if (message instanceof SystemMessage systemMessage) {
			return Stream.ofNullable(systemMessage.text());
		}
		if (message instanceof AiMessage aiMessage) {
			return Stream.ofNullable(aiMessage.text());
		}
		List<Content> contents;
		if (message instanceof UserMessage userMessage) {
			contents = userMessage.contents();
		}
		else if (message instanceof ToolExecutionResultMessage toolMessage) {
			contents = toolMessage.contents();
		}
		else {
			return Stream.empty();
		}
		return contents.stream().filter(TextContent.class::isInstance).map(TextContent.class::cast).map(TextContent::text);
	}

	/**
	 * 处理 LLM 调用出错的情况
	 * <p>
	 * 当 AI 模型调用失败时，记录错误信息到聊天记录中， 方便后续排查问题和统计错误率。
	 * </p>
	 * @param errorContext 错误上下文，包含错误信息和相关数据
	 */
	@Override
	public void onError(ChatModelErrorContext errorContext) {
		Throwable error = errorContext.error();

		if (Objects.isNull(ChatMessageContextHolder.get())
				|| Objects.isNull(ChatMessageContextHolder.get().getMessageKey())) {
			return;
		}

		Long messageKey = ChatMessageContextHolder.get().getMessageKey();
		if (Objects.isNull(messageKey)) {
			return;
		}

		chatRecordService.saveRecord(errorContext.attributes(), error.getMessage(), false);
	}

}
