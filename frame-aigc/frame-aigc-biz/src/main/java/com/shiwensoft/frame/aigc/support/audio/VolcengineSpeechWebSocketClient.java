package com.shiwensoft.frame.aigc.support.audio;

import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 火山引擎语音 WebSocket 客户端。
 *
 * @author frame
 * @date 2026/6/20
 */
@Slf4j
public class VolcengineSpeechWebSocketClient implements WebSocket.Listener, AutoCloseable {

	private final URI uri;

	private final Map<String, String> headers;

	private final Duration connectTimeout;

	private final LinkedBlockingQueue<VolcengineSpeechProtocol.Message> messages = new LinkedBlockingQueue<>();

	private final CompletableFuture<Void> opened = new CompletableFuture<>();

	private final CountDownLatch closed = new CountDownLatch(1);

	private final AtomicReference<Throwable> errorRef = new AtomicReference<>();

	private final ByteArrayOutputStream binaryBuffer = new ByteArrayOutputStream();

	private volatile WebSocket webSocket;

	public VolcengineSpeechWebSocketClient(URI uri, Map<String, String> headers, Duration connectTimeout) {
		this.uri = uri;
		this.headers = headers;
		this.connectTimeout = connectTimeout;
	}

	public void connect() {
		HttpClient httpClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
		WebSocket.Builder builder = httpClient.newWebSocketBuilder();
		headers.forEach(builder::header);
		try {
			webSocket = builder.buildAsync(uri, this).join();
			opened.orTimeout(connectTimeout.toMillis(), TimeUnit.MILLISECONDS).join();
		}
		catch (CompletionException e) {
			throw new IllegalStateException("连接火山语音 WebSocket 失败", e.getCause() == null ? e : e.getCause());
		}
	}

	public void send(byte[] frame) {
		WebSocket socket = webSocket;
		if (socket == null) {
			throw new IllegalStateException("火山语音 WebSocket 尚未连接");
		}
		socket.sendBinary(ByteBuffer.wrap(frame), true).join();
	}

	public Optional<VolcengineSpeechProtocol.Message> receive(Duration timeout) {
		try {
			VolcengineSpeechProtocol.Message message = messages.poll(timeout.toMillis(), TimeUnit.MILLISECONDS);
			if (message == null && errorRef.get() != null) {
				throw new IllegalStateException("火山语音 WebSocket 接收失败", errorRef.get());
			}
			return Optional.ofNullable(message);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("等待火山语音响应被中断", e);
		}
	}

	@Override
	public void onOpen(WebSocket webSocket) {
		WebSocket.Listener.super.onOpen(webSocket);
		opened.complete(null);
	}

	@Override
	public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
		byte[] chunk = new byte[data.remaining()];
		data.get(chunk);
		try {
			byte[] frame = mergeFrame(chunk, last);
			if (frame.length > 0) {
				messages.offer(VolcengineSpeechProtocol.decode(frame));
			}
		}
		catch (Exception e) {
			errorRef.compareAndSet(null, e);
		}
		webSocket.request(1);
		return CompletableFuture.completedFuture(null);
	}

	@Override
	public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
		closed.countDown();
		return WebSocket.Listener.super.onClose(webSocket, statusCode, reason);
	}

	@Override
	public void onError(WebSocket webSocket, Throwable error) {
		errorRef.compareAndSet(null, error);
		closed.countDown();
	}

	@Override
	public void close() {
		WebSocket socket = webSocket;
		if (socket == null) {
			return;
		}
		try {
			socket.sendClose(WebSocket.NORMAL_CLOSURE, "bye").orTimeout(3, TimeUnit.SECONDS).join();
			closed.await(3, TimeUnit.SECONDS);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			log.warn("关闭火山语音 WebSocket 被中断", e);
		}
		catch (Exception e) {
			log.warn("关闭火山语音 WebSocket 失败", e);
		}
	}

	private byte[] mergeFrame(byte[] chunk, boolean last) throws IOException {
		synchronized (binaryBuffer) {
			if (binaryBuffer.size() == 0 && last) {
				return chunk;
			}

			binaryBuffer.write(chunk);
			if (!last) {
				return new byte[0];
			}

			byte[] frame = binaryBuffer.toByteArray();
			binaryBuffer.reset();
			return frame;
		}
	}

}
