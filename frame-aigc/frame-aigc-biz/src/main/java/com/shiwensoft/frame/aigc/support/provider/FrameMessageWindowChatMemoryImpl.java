package com.shiwensoft.frame.aigc.support.provider;

import cn.hutool.core.util.StrUtil;
import dev.langchain4j.data.message.*;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import dev.langchain4j.store.memory.chat.InMemoryChatMemoryStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

import static dev.langchain4j.internal.ValidationUtils.ensureGreaterThanZero;
import static dev.langchain4j.internal.ValidationUtils.ensureNotNull;

/**
 * 消息窗口聊天记忆实现
 * <p>
 * 实现了基于滑动窗口的聊天记忆管理 支持限制历史消息数量，自动淘汰旧消息 特殊处理系统消息、工具调用消息等复杂场景
 *
 * @author frame
 * @date 2024/12/17
 */
public class FrameMessageWindowChatMemoryImpl implements ChatMemory {

	private static final Logger log = LoggerFactory.getLogger(FrameMessageWindowChatMemoryImpl.class);

	/**
     * default 临时会话标识：无记忆单轮对话，新一轮用户消息到来时清空历史
	 */
	private static final String DEFAULT_ID = "default";

	/**
	 * 会话ID
	 */
	private final Object id;

	/**
	 * 最大消息数量限制
	 */
	private final Integer maxMessages;

	/**
	 * 聊天记忆存储
	 */
	private final ChatMemoryStore store;

	private FrameMessageWindowChatMemoryImpl(FrameMessageWindowChatMemoryImpl.Builder builder) {
		this.id = ensureNotNull(builder.id, "id");
		this.maxMessages = ensureGreaterThanZero(builder.maxMessages, "maxMessages");
		this.store = ensureNotNull(builder.store, "store");
	}

	/**
	 * 保证系统消息唯一且位于列表首位：保留最后一条系统消息，移除其余系统消息并置顶
	 * @param messages 消息列表（原地修改）
	 */
	private static void moveSystemMessageToStart(List<ChatMessage> messages) {
		SystemMessage.findLast(messages).ifPresent(systemMessage -> {
			messages.removeIf(message -> message instanceof SystemMessage);
			messages.add(0, systemMessage);
		});
	}

	/**
     * 是否为 default 临时会话（无记忆，新一轮用户消息到来时清空历史）
	 */
	private boolean isDefault() {
		return DEFAULT_ID.equals(id.toString());
	}

	/**
	 * 确保消息列表符合容量限制
	 * <p>
	 * 当消息数量超过限制时，自动淘汰最旧的消息 特殊处理系统消息和工具调用相关消息
	 * @param messages 消息列表
	 * @param maxMessages 最大消息数
	 */
	private static void ensureCapacity(List<ChatMessage> messages, int maxMessages) {
		while (messages.size() > maxMessages) {

			int messageToEvictIndex = 0;
			// 保留系统消息，从第二条消息开始淘汰
			if (messages.get(0) instanceof SystemMessage) {
				messageToEvictIndex = 1;
			}

			ChatMessage evictedMessage = messages.remove(messageToEvictIndex);
			log.trace("淘汰消息以满足容量要求: {}", evictedMessage);

			// 如果淘汰的是包含工具调用的AI消息，需要同时淘汰相关的工具执行结果消息
			if (evictedMessage instanceof AiMessage && ((AiMessage) evictedMessage).hasToolExecutionRequests()) {
				while (messages.size() > messageToEvictIndex
						&& messages.get(messageToEvictIndex) instanceof ToolExecutionResultMessage) {
					// 某些LLM（如OpenAI）不允许孤立的ToolExecutionResultMessage
					// 必须自动淘汰失去对应AiMessage的工具执行结果消息
					ChatMessage orphanToolExecutionResultMessage = messages.remove(messageToEvictIndex);
					log.trace("淘汰孤立的工具执行结果消息: {}", orphanToolExecutionResultMessage);
				}
			}
		}
	}

	public static FrameMessageWindowChatMemoryImpl.Builder builder() {
		return new FrameMessageWindowChatMemoryImpl.Builder();
	}

	public static FrameMessageWindowChatMemoryImpl withMaxMessages(int maxMessages) {
		return builder().maxMessages(maxMessages).build();
	}

	@Override
	public Object id() {
		return id;
	}

	/**
	 * 添加消息到聊天记忆
	 * <p>
     * 系统消息与官方 MessageWindowChatMemory 对齐：相同则跳过写入，不同则替换；
     * default 会话在新一轮用户消息到来时清空历史，轮内的工具调用链保持完整
	 * @param message 要添加的消息
	 */
	@Override
	public void add(ChatMessage message) {
		List<ChatMessage> messages = messages();
        // 系统消息去重：相同的系统消息直接跳过（避免每轮重复写 store），不同则替换旧的
        if (message instanceof SystemMessage) {
            Optional<SystemMessage> existingSystemMessage = SystemMessage.findLast(messages);
            if (existingSystemMessage.isPresent()) {
                if (existingSystemMessage.get().equals(message)) {
                    return;
                }
                messages.remove(existingSystemMessage.get());
            }
        }
        // default 临时会话：仅在新一轮用户消息到来时清空历史（保留系统消息）；
        // 不能对 AI/工具消息触发清空，否则工具调用链被拆散，产生孤立的工具结果消息
        if (isDefault() && message instanceof UserMessage) {
			messages.removeIf(chatMessage -> !(chatMessage instanceof SystemMessage));
		}
		messages.add(message);
		ensureCapacity(messages, maxMessages);
		store.updateMessages(id, messages);
	}

	/**
	 * 获取消息列表
	 * <p>
	 * 自动清理空白消息，确保消息格式正确
	 * @return 处理后的消息列表
	 */
	@Override
	public List<ChatMessage> messages() {
		List<ChatMessage> messages = new ArrayList<>(store.getMessages(id));

        // 先清理空白消息再限容，避免空白消息占用窗口配额挤掉有效历史
		Iterator<ChatMessage> iterator = messages.iterator();
		while (iterator.hasNext()) {
			ChatMessage message = iterator.next();

            // 清理空白的用户消息；多模态消息（图片等）无 singleText，调用会抛异常，直接保留
            if (message instanceof UserMessage userMessage && userMessage.hasSingleText()) {
				if (StrUtil.isBlank(userMessage.singleText()) || StrUtil.isNullOrUndefined(userMessage.singleText())) {
					iterator.remove();
				}
			}

            // 清理空白的AI消息；纯工具调用消息 text 为 null，删除会导致工具结果消息孤立，必须保留
            if (message instanceof AiMessage aiMessage && !aiMessage.hasToolExecutionRequests()) {
				if (StrUtil.isBlank(aiMessage.text()) || StrUtil.isNullOrUndefined(aiMessage.text())) {
					iterator.remove();
				}
			}
		}

        ensureCapacity(messages, maxMessages);
		moveSystemMessageToStart(messages);
		return messages;
	}

	@Override
	public void clear() {
		store.deleteMessages(id);
	}

	/**
	 * 构建器类
	 */
	public static class Builder {

		private Object id = DEFAULT_ID;

		private Integer maxMessages;

		private ChatMemoryStore store = new InMemoryChatMemoryStore();

		/**
		 * 设置会话ID
		 * @param id 会话ID，如果不提供则使用"default"
		 * @return 构建器
		 */
		public FrameMessageWindowChatMemoryImpl.Builder id(Object id) {
			this.id = id;
			return this;
		}

		/**
		 * 设置最大消息数量
		 * @param maxMessages 要保留的最大消息数，超出时会淘汰最旧的消息
		 * @return 构建器
		 */
		public FrameMessageWindowChatMemoryImpl.Builder maxMessages(Integer maxMessages) {
			this.maxMessages = maxMessages;
			return this;
		}

		/**
		 * 设置聊天记忆存储
		 * @param store 负责存储聊天记忆状态的存储器，如果不提供则使用内存存储
		 * @return 构建器
		 */
		public FrameMessageWindowChatMemoryImpl.Builder chatMemoryStore(ChatMemoryStore store) {
			this.store = store;
			return this;
		}

		public FrameMessageWindowChatMemoryImpl build() {
			return new FrameMessageWindowChatMemoryImpl(this);
		}

	}

}
