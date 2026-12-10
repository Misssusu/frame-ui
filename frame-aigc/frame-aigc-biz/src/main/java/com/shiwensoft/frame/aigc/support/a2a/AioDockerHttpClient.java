package com.shiwensoft.frame.aigc.support.a2a;

import com.github.dockerjava.transport.DockerHttpClient;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.Flow;

/** 仅承载本运行时的有限 Docker JSON/exec 响应；完整接收使等待正文同样可取消。 */
final class AioDockerHttpClient implements DockerHttpClient {

	private static final int MAX_RESPONSE_BYTES = 8 * 1024 * 1024;

	private final URI endpoint;

	private final Duration timeout;

	private final HttpClient client = HttpClient.newBuilder()
		.version(HttpClient.Version.HTTP_1_1)
		.connectTimeout(Duration.ofSeconds(5))
		.build();

	AioDockerHttpClient(URI endpoint, Duration timeout) {
		this.endpoint = endpoint;
		this.timeout = timeout;
	}

	/**
	 * SDK 负责 Docker 协议；每次等待可中断，且正文最多 8 MiB。
	 * @param request SDK 生成的有限请求
	 * @return 已完整接收的响应
	 * @throws IllegalStateException 请求被中断
	 * @throws UncheckedIOException 请求失败、超时或响应超限
	 * @throws UnsupportedOperationException 请求需要流式上传或双向 attach
	 */
	@Override
	public Response execute(Request request) {
		if (Objects.nonNull(request.hijackedInput())
				|| (Objects.isNull(request.bodyBytes()) && Objects.nonNull(request.body()))) {
			throw new UnsupportedOperationException("Docker 流式上传及双向 attach 不受支持");
		}
		var body = Objects.isNull(request.bodyBytes()) ? HttpRequest.BodyPublishers.noBody()
				: HttpRequest.BodyPublishers.ofByteArray(request.bodyBytes());
		var outgoing = HttpRequest.newBuilder(endpoint.resolve(request.path()))
			.timeout(timeout)
			.method(request.method(), body);
		request.headers().forEach(outgoing::header);
		var pending = client.sendAsync(outgoing.build(), info -> new LimitedBody());
		try {
			var incoming = pending.get(timeout.toNanos(), TimeUnit.NANOSECONDS);
			var input = new ByteArrayInputStream(incoming.body());
			return new Response() {
				@Override
				public int getStatusCode() {
					return incoming.statusCode();
				}

				@Override
				public Map<String, List<String>> getHeaders() {
					return incoming.headers().map();
				}

				@Override
				public InputStream getBody() {
					return input;
				}

				@Override
				public void close() {
					/* 正文已接收完成，无活动连接需要关闭。 */ }
			};
		}
		catch (InterruptedException error) {
			pending.cancel(true);
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Docker 请求已取消", error);
		}
		catch (TimeoutException error) {
			pending.cancel(true);
			throw new UncheckedIOException(new java.net.SocketTimeoutException("Docker 请求超时"));
		}
		catch (ExecutionException error) {
			// 不将远端异常详情及 cause 传播到业务层。
			throw new UncheckedIOException(new IOException("Docker 请求失败"));
		}
	}

	/** 仅运行时整体停止后关闭共享客户端，单个请求取消不影响其他用户。 */
	@Override
	public void close() throws IOException {
		if (client instanceof AutoCloseable closeable) {
			try {
				closeable.close();
			}
			catch (Exception error) {
				throw new IOException("Docker HTTP 客户端关闭失败", error);
			}
		}
	}

	/** 用 JDK 收集正文，并在超限时立即取消网络订阅。 */
	private static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {

		private final HttpResponse.BodySubscriber<byte[]> delegate = HttpResponse.BodySubscribers.ofByteArray();

		private Flow.Subscription subscription;

		private long bytes;

		@Override
		public CompletionStage<byte[]> getBody() {
			return delegate.getBody();
		}

		@Override
		public void onSubscribe(Flow.Subscription subscription) {
			this.subscription = subscription;
			delegate.onSubscribe(subscription);
		}

		@Override
		public void onNext(List<ByteBuffer> buffers) {
			for (var buffer : buffers)
				bytes += buffer.remaining();
			if (bytes > MAX_RESPONSE_BYTES) {
				subscription.cancel();
				delegate.onError(new IOException("Docker 响应超过大小限制"));
			}
			else
				delegate.onNext(buffers);
		}

		@Override
		public void onError(Throwable error) {
			delegate.onError(error);
		}

		@Override
		public void onComplete() {
			delegate.onComplete();
		}

	}

}
