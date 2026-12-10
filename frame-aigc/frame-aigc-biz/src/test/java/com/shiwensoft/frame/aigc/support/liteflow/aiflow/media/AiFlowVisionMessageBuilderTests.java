package com.shiwensoft.frame.aigc.support.liteflow.aiflow.media;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AiFlowVisionMessageBuilderTests {

	@Test
	void appendsImagesToLastUserMessageWithoutChangingMessageOrder() {
		List<ChatMessage> source = List.of(SystemMessage.from("system"), UserMessage.from("first question"),
				AiMessage.from("first answer"), UserMessage.from("final question"));
		List<AiFlowMedia> media = List.of(new AiFlowMedia(new byte[] { 1, 2, 3 }, "image/png"),
				new AiFlowMedia(new byte[] { 4, 5, 6 }, "image/jpeg"));

		List<ChatMessage> result = AiFlowVisionMessageBuilder.merge(source, media);

		assertThat(result).hasSize(4);
		assertThat(result.get(0)).isInstanceOf(SystemMessage.class);
		assertThat(result.get(1)).isInstanceOf(UserMessage.class);
		assertThat(result.get(2)).isInstanceOf(AiMessage.class);
		UserMessage finalMessage = (UserMessage) result.get(3);
		assertThat(finalMessage.contents()).hasSize(3);
		assertThat(finalMessage.contents().get(0)).isInstanceOf(TextContent.class);
		assertThat(finalMessage.contents().get(1)).isInstanceOf(ImageContent.class);
		assertThat(finalMessage.contents().get(2)).isInstanceOf(ImageContent.class);
		assertThat(((TextContent) finalMessage.contents().get(0)).text()).isEqualTo("final question");
	}

}
