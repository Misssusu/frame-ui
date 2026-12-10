package com.shiwensoft.frame.aigc.support.provider;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.invocation.InvocationContext;
import dev.langchain4j.model.chat.response.StreamingHandle;
import dev.langchain4j.service.tool.ToolExecutionResult;
import dev.langchain4j.service.tool.ToolExecutor;
import lombok.extern.slf4j.Slf4j;

import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * 单次 MCP 聊天的取消上下文。
 * <p>
 * 将 HTTP/SSE 订阅生命周期与模型流、MCP 工具调用及客户端租约关联起来。
 *
 * @author frame
 * @date 2026/8/19
 */
@Slf4j
public final class McpChatCancellation {

	private static final ThreadLocal<McpChatCancellation> CURRENT = new ThreadLocal<>();

	private final AtomicBoolean cancelled = new AtomicBoolean();

	private final AtomicBoolean finished = new AtomicBoolean();

	private final AtomicBoolean resourcesClosed = new AtomicBoolean();

	private final AtomicReference<StreamingHandle> streamingHandle = new AtomicReference<>();

	private final Set<TrackedOperation> operations = ConcurrentHashMap.newKeySet();

	private final Set<AutoCloseable> resources = ConcurrentHashMap.newKeySet();

	/**
	 * 包装 MCP 工具，使 transport 能识别当前聊天的取消上下文。
	 * @param delegate 原工具执行器
	 * @return 支持取消上下文的工具执行器
	 */
	public ToolExecutor wrap(ToolExecutor delegate) {
		return new ToolExecutor() {
			@Override
			public String execute(ToolExecutionRequest request, Object memoryId) {
				return inContext(() -> delegate.execute(request, memoryId));
			}

			@Override
			public ToolExecutionResult executeWithContext(ToolExecutionRequest request,
					InvocationContext invocationContext) {
				return inContext(() -> delegate.executeWithContext(request, invocationContext));
			}
		};
	}

	/**
	 * 记录当前模型流句柄。
	 * @param handle 模型流句柄
	 */
	public void track(StreamingHandle handle) {
		if (handle == null || finished.get()) {
			return;
		}
		streamingHandle.set(handle);
		if (cancelled.get() && streamingHandle.compareAndSet(handle, null)) {
			cancelStreaming(handle);
		}
	}

	/**
	 * 记录当前 MCP transport 操作。
	 * @param operation transport 返回的 future
	 * @param protocolCancellation 共享通道需要发送的协议取消动作
	 */
	void track(CompletableFuture<?> operation, Runnable protocolCancellation) {
		if (operation == null || finished.get()) {
			return;
		}
		TrackedOperation trackedOperation = new TrackedOperation(operation, protocolCancellation);
		operations.add(trackedOperation);
		operation.whenComplete((ignored, throwable) -> operations.remove(trackedOperation));
		if (cancelled.get()) {
			trackedOperation.cancel();
		}
		else if (finished.get()) {
			operations.remove(trackedOperation);
		}
	}

	/**
	 * 注册聊天结束时需要释放的资源。
	 * @param resource 资源
	 */
	public void onClose(AutoCloseable resource) {
		if (resource == null) {
			return;
		}
		if (resourcesClosed.get()) {
			closeQuietly(resource);
			return;
		}
		resources.add(resource);
		if (resourcesClosed.get() && resources.remove(resource)) {
			closeQuietly(resource);
		}
	}

	/**
	 * 取消当前聊天及其在途调用。
	 */
	public void cancel() {
		if (finished.get() || !cancelled.compareAndSet(false, true)) {
			return;
		}
		StreamingHandle handle = streamingHandle.getAndSet(null);
		if (handle != null) {
			cancelStreaming(handle);
		}
		operations.forEach(TrackedOperation::cancel);
		closeResources();
	}

	/**
	 * 标记聊天正常结束并释放客户端租约。
	 */
	public void finish() {
		if (!finished.compareAndSet(false, true)) {
			return;
		}
		streamingHandle.set(null);
		operations.clear();
		closeResources();
	}

	/**
	 * 当前聊天是否已因订阅取消或主动中止而进入取消态。
	 * @return {@code true} 表示已调用 {@link #cancel()}；{@link #finish()} 不会把该值置为 {@code true}
	 */
	public boolean isCancelled() {
		return cancelled.get();
	}

	/**
	 * 当前聊天是否已结束，不再跟踪流句柄或 MCP 操作。
	 * @return {@code true} 表示已 {@link #cancel()} 或 {@link #finish()}；之后的 {@code track}/{@code onClose} 不再登记
	 */
	public boolean isTerminated() {
		return cancelled.get() || finished.get();
	}

	static McpChatCancellation current() {
		return CURRENT.get();
	}

	private <T> T inContext(Supplier<T> action) {
		if (cancelled.get()) {
			throw new CancellationException("MCP chat was cancelled");
		}
		McpChatCancellation previous = CURRENT.get();
		CURRENT.set(this);
		try {
			return action.get();
		}
		finally {
			if (previous == null) {
				CURRENT.remove();
			}
			else {
				CURRENT.set(previous);
			}
		}
	}

	private void closeResources() {
		if (!resourcesClosed.compareAndSet(false, true)) {
			return;
		}
		resources.forEach(this::closeQuietly);
		resources.clear();
	}

	private void cancelStreaming(StreamingHandle handle) {
		try {
			handle.cancel();
		}
		catch (RuntimeException ex) {
			log.debug("当前模型不支持主动取消流式响应", ex);
		}
	}

	private void closeQuietly(AutoCloseable resource) {
		try {
			resource.close();
		}
		catch (Exception ex) {
			log.warn("释放 MCP 聊天资源失败", ex);
		}
	}

	private static final class TrackedOperation {

		private final CompletableFuture<?> operation;

		private final Runnable protocolCancellation;

		private final AtomicBoolean cancellationSent = new AtomicBoolean();

		private TrackedOperation(CompletableFuture<?> operation, Runnable protocolCancellation) {
			this.operation = operation;
			this.protocolCancellation = protocolCancellation;
		}

		private void cancel() {
			if (operation.isDone() || !cancellationSent.compareAndSet(false, true)) {
				return;
			}
			operation.cancel(true);
			try {
				protocolCancellation.run();
			}
			catch (RuntimeException ex) {
				log.warn("发送 MCP 工具取消通知失败", ex);
			}
		}
	}

}
