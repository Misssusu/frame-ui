package com.shiwensoft.frame.aigc.support.liteflow.aiflow.media;

import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.UserMessage;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * 将运行时图片合并到最后一条用户消息。
 */
public final class AiFlowVisionMessageBuilder {

	private AiFlowVisionMessageBuilder() {
	}

	/**
	 * 保持 {@code source} 原有顺序，把图片追加到最后一条 USER 消息的 contents。
	 * @param source 已渲染的对话消息，不能为 null，且至少包含一条 {@link UserMessage}
	 * @param media 已规范化图片，不能为 null 或空
	 * @return 新的消息列表；除最后一条 USER 消息外，其余元素与 {@code source} 相同
	 * @throws FlowException {@code source} 为 null、缺少 USER 消息，或 {@code media} 为空
	 */
	public static List<ChatMessage> merge(List<ChatMessage> source, List<AiFlowMedia> media) {
		if (source == null) {
			throw FlowException.invalidParam("多模态调用消息列表不能为空");
		}
		if (media == null || media.isEmpty()) {
			throw FlowException.invalidParam("多模态输入不能为空");
		}

		List<ChatMessage> messages = new ArrayList<>(source);
		int userMessageIndex = -1;
		for (int index = messages.size() - 1; index >= 0; index--) {
			if (messages.get(index) instanceof UserMessage) {
				userMessageIndex = index;
				break;
			}
		}
		if (userMessageIndex < 0) {
			throw FlowException.invalidParam("多模态调用需要至少一条用户消息");
		}

		UserMessage userMessage = (UserMessage) messages.get(userMessageIndex);
		List<Content> contents = new ArrayList<>(userMessage.contents());
		media.forEach(item -> contents
			.add(ImageContent.from(Base64.getEncoder().encodeToString(item.bytes()), item.mediaType())));
		messages.set(userMessageIndex, UserMessage.from(contents));
		return messages;
	}

}
