package com.shiwensoft.frame.aigc.support.a2a;

import com.shiwensoft.frame.aigc.config.properties.A2aAgentProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class AioDockerHttpClientTests {

	@Test
	void cancelsBeforeHeadersAndDuringBodyWithoutClosingSharedClient() throws Exception {
		for (boolean sendHeaders : new boolean[] { false, true }) {
			var entered = new CountDownLatch(1);
			var release = new CountDownLatch(1);
			var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
			var threads = Executors.newCachedThreadPool();
			server.setExecutor(threads);
			server.createContext("/", exchange -> {
				try {
					if (exchange.getRequestURI().getPath().contains("slow")) {
						if (sendHeaders) {
							exchange.sendResponseHeaders(200, 100);
							exchange.getResponseBody().write('{');
							exchange.getResponseBody().flush();
						}
						entered.countDown();
						release.await(10, TimeUnit.SECONDS);
					}
					else {
						byte[] json = "{\"Id\":\"healthy\"}".getBytes(StandardCharsets.UTF_8);
						exchange.sendResponseHeaders(200, json.length);
						exchange.getResponseBody().write(json);
					}
				}
				catch (InterruptedException error) {
					Thread.currentThread().interrupt();
				}
				finally {
					exchange.close();
				}
			});
			server.start();
			var properties = new A2aAgentProperties();
			properties.getAio().setDockerEndpoint("http://127.0.0.1:" + server.getAddress().getPort());
			properties.getAio().setRequestTimeout(Duration.ofSeconds(8));
			try (var client = new AioDockerConfiguration().a2aDockerClient(properties)) {
				var failure = new AtomicReference<Throwable>();
				var interrupted = new AtomicBoolean();
				var caller = new Thread(() -> {
					try {
						client.inspectImageCmd("slow").exec();
					}
					catch (Throwable error) {
						failure.set(error);
						interrupted.set(Thread.currentThread().isInterrupted());
					}
				});
				caller.start();
				try {
					assertThat(entered.await(3, TimeUnit.SECONDS)).isTrue();
					caller.interrupt();
					caller.join(1000);
					assertThat(caller.isAlive()).as("sendHeaders=%s", sendHeaders).isFalse();
					assertThat(failure.get()).isNotNull();
					assertThat(interrupted).isTrue();
					assertThat(client.inspectImageCmd("healthy").exec().getId()).isEqualTo("healthy");
				}
				finally {
					release.countDown();
					caller.join(3000);
				}
			}
			finally {
				release.countDown();
				server.stop(0);
				threads.shutdownNow();
			}
		}
	}

}
