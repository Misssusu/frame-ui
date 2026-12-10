package com.shiwensoft.frame.aigc.support.handler.websearch;

import cn.hutool.extra.spring.SpringUtil;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.WebSearchEnums;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WebSearchProviderTests {

	@Test
	void prefersDeepSeekWithoutLookingUpLowerPriorityChannels() throws Exception {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		AtomicReference<String> authorization = new AtomicReference<>();
		server.createContext("/v1/tools/search", exchange -> {
			authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
			byte[] response = """
					{"results":[{"title":"DeepSeek","url":"https://example.com","summary":"搜索摘要"}]}
					""".getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, response.length);
			exchange.getResponseBody().write(response);
			exchange.close();
		});
		server.start();
		ModelProvider models = mock(ModelProvider.class);
		AiModelService modelService = mock(AiModelService.class);
		AiModelEntity model = new AiModelEntity();
		model.setProvider("DeepSeek");
		model.setEnabled("1");
		model.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
		model.setApiKey("test-key");
		when(modelService.getByModelName(WebSearchEnums.DEEPSEEK.getName())).thenReturn(model);
		var previousContext = SpringUtil.getApplicationContext();
		SpringUtil spring = new SpringUtil();
		try (StaticApplicationContext context = new StaticApplicationContext()) {
			context.getBeanFactory().registerSingleton("modelProvider", models);
			spring.setApplicationContext(context);
			WebSearchProvider provider = new WebSearchProvider(modelService, new AiKnowledgeProperties());
			assertThat(provider.search("搜索示例")).contains("搜索摘要");
			assertThat(authorization.get()).isEqualTo("Bearer test-key");
			verify(modelService).getByModelName(WebSearchEnums.DEEPSEEK.getName());
			verifyNoMoreInteractions(modelService);
			verifyNoInteractions(models);
		}
		finally {
			spring.setApplicationContext(previousContext);
			server.stop(0);
		}
	}

}
