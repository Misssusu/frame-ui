package com.shiwensoft.frame.aigc.support.a2a;

import cn.hutool.core.util.StrUtil;
import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientImpl;
import com.shiwensoft.frame.aigc.config.properties.A2aAgentProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.URI;
import java.util.Objects;

@Configuration(proxyBeanMethods = false)
class AioDockerConfiguration {

	/** 由运行时在停止接收操作后关闭，避免关闭顺序影响正在执行的 Docker 请求。 */
	@Bean(destroyMethod = "")
	DockerClient a2aDockerClient(A2aAgentProperties properties) {
		URI endpoint = URI.create(properties.getAio().getDockerEndpoint());
		if (Objects.isNull(endpoint.getHost()) || Objects.nonNull(endpoint.getUserInfo())
				|| !("http".equals(endpoint.getScheme()) || "https".equals(endpoint.getScheme()))
				|| (StrUtil.isNotEmpty(endpoint.getPath()) && !StrUtil.SLASH.equals(endpoint.getPath()))
				|| Objects.nonNull(endpoint.getQuery()) || Objects.nonNull(endpoint.getFragment())) {
			throw new IllegalArgumentException("AIO docker-endpoint 必须是 http(s)://主机:端口");
		}
		int port = endpoint.getPort() >= 0 ? endpoint.getPort() : "https".equals(endpoint.getScheme()) ? 443 : 80;
		// SDK 配置使用 tcp URI；实际传输保留原地址的 HTTP/HTTPS 和默认 TLS 校验。
		URI transportEndpoint;
		try {
			transportEndpoint = new URI("tcp", null, endpoint.getHost(), port, StrUtil.EMPTY, null, null);
		}
		catch (java.net.URISyntaxException error) {
			throw new IllegalArgumentException("无效的 Docker 地址", error);
		}
		var config = new DefaultDockerClientConfig.Builder().withDockerHost(transportEndpoint.toString())
			.withDockerTlsVerify(false)
			.build();
		return DockerClientImpl.getInstance(config,
				new AioDockerHttpClient(endpoint, properties.getAio().getRequestTimeout()));
	}

}
