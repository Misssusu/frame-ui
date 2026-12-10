package com.shiwensoft.frame.aigc.support.provider;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FrameMessageWindowChatMemoryImplTests {

	@Test
	void keepsUpdatedSystemMessageFirst() {
		FrameMessageWindowChatMemoryImpl memory = FrameMessageWindowChatMemoryImpl.builder()
			.id("chat-1")
			.maxMessages(10)
			.build();

		memory.add(SystemMessage.from("system v1"));
		memory.add(UserMessage.from("q1"));
		memory.add(AiMessage.from("a1"));
		memory.add(SystemMessage.from("system v2"));

		List<ChatMessage> messages = memory.messages();
		assertThat(messages).hasSize(3);
		assertThat(messages.get(0)).isInstanceOf(SystemMessage.class);
		assertThat(((SystemMessage) messages.get(0)).text()).isEqualTo("system v2");
		assertThat(messages).filteredOn(message -> message instanceof SystemMessage).hasSize(1);
		assertThat(((UserMessage) messages.get(1)).singleText()).isEqualTo("q1");
		assertThat(((AiMessage) messages.get(2)).text()).isEqualTo("a1");
	}

	@Test
	void defaultSessionKeepsOnlySystemAndLatest() {
		FrameMessageWindowChatMemoryImpl memory = FrameMessageWindowChatMemoryImpl.builder().maxMessages(10).build();

		memory.add(SystemMessage.from("sys"));
		memory.add(UserMessage.from("q1"));
		memory.add(AiMessage.from("a1"));
		memory.add(UserMessage.from("q2"));

		List<ChatMessage> messages = memory.messages();
		// default 会话无记忆：仅保留系统消息与最新一条消息
		assertThat(messages).hasSize(2);
		assertThat(messages.get(0)).isInstanceOf(SystemMessage.class);
		assertThat(((SystemMessage) messages.get(0)).text()).isEqualTo("sys");
		assertThat(((UserMessage) messages.get(1)).singleText()).isEqualTo("q2");
	}

}
