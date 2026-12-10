package com.shiwensoft.frame.aigc.support.provider;

import dev.langchain4j.model.chat.response.StreamingHandle;
import dev.langchain4j.service.tool.ToolExecutor;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class McpChatCancellationTests {

	@Test
	void cancelStopsTrackedWorkAndClosesResourcesOnce() throws Exception {
		McpChatCancellation cancellation = new McpChatCancellation();
		StreamingHandle streamingHandle = mock(StreamingHandle.class);
		CompletableFuture<Void> operation = new CompletableFuture<>();
		AtomicInteger protocolCancellationCount = new AtomicInteger();
		AutoCloseable resource = mock(AutoCloseable.class);

		cancellation.track(streamingHandle);
		cancellation.track(operation, protocolCancellationCount::incrementAndGet);
		cancellation.onClose(resource);

		cancellation.cancel();
		cancellation.cancel();

		verify(streamingHandle).cancel();
		verify(resource).close();
		assertThat(operation).isCancelled();
		assertThat(protocolCancellationCount).hasValue(1);
		assertThat(cancellation.isCancelled()).isTrue();
	}

	@Test
	void finishReleasesResourcesWithoutCancellingCompletedStream() throws Exception {
		McpChatCancellation cancellation = new McpChatCancellation();
		StreamingHandle streamingHandle = mock(StreamingHandle.class);
		AutoCloseable resource = mock(AutoCloseable.class);

		cancellation.track(streamingHandle);
		cancellation.onClose(resource);
		cancellation.finish();
		cancellation.cancel();

		verify(streamingHandle, never()).cancel();
		verify(resource).close();
		assertThat(cancellation.isTerminated()).isTrue();
	}

	@Test
	void wrappedToolPublishesCancellationOnlyDuringExecution() {
		McpChatCancellation cancellation = new McpChatCancellation();
		AtomicBoolean contextVisible = new AtomicBoolean();
		ToolExecutor delegate = (request, memoryId) -> {
			contextVisible.set(McpChatCancellation.current() == cancellation);
			return "ok";
		};

		String result = cancellation.wrap(delegate).execute(null, "conversation");

		assertThat(result).isEqualTo("ok");
		assertThat(contextVisible).isTrue();
		assertThat(McpChatCancellation.current()).isNull();
	}

}
