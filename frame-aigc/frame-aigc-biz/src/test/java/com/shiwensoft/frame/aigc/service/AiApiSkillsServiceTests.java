package com.shiwensoft.frame.aigc.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.controller.AiApiSkillsController;
import com.shiwensoft.frame.aigc.service.impl.AiApiSkillsServiceImpl;
import com.shiwensoft.frame.common.security.component.PermissionService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springdoc.webmvc.api.OpenApiWebMvcResource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.annotation.AnnotationTemplateExpressionDefaults;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiApiSkillsServiceTests {

	private static final byte[] DOCUMENT = """
			{"openapi":"3.0.1","servers":[{"url":"/admin"}],
			 "paths":{"/user/page":{"get":{"summary":"用户分页"}}},
			 "components":{"schemas":{"User":{"type":"object"}}}}
			""".getBytes(StandardCharsets.UTF_8);

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void readsSchemaThroughPermissionProtectedControllerWithoutPublicSwagger(boolean micro) throws Exception {
		HttpServer internal = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		AtomicInteger requests = new AtomicInteger();
		internal.createContext("/v3/api-docs", exchange -> {
			requests.incrementAndGet();
			exchange.sendResponseHeaders(200, DOCUMENT.length);
			exchange.getResponseBody().write(DOCUMENT);
			exchange.close();
		});
		// 公网入口保持屏蔽；业务接口只能读取上面的内部端点。
		internal.createContext("/api/", exchange -> {
			exchange.sendResponseHeaders(403, -1);
			exchange.close();
		});
		internal.start();
		try (AnnotationConfigApplicationContext context = controllerContext(
				service(micro, internal.getAddress().getPort()))) {
			authenticate("knowledge_apiSkills_view");
			AiApiSkillsController controller = context.getBean(AiApiSkillsController.class);
			String id = controller.services().getData().get(0).id();
			assertThat(id).isEqualTo(micro ? "frame-upms-biz" : "local");
			assertThat(controller.schema(id, request()).getData())
				.isEqualTo(new ObjectMapper().readValue(DOCUMENT, java.util.Map.class));
			assertThat(requests.get()).isEqualTo(micro ? 1 : 0);
		}
		finally {
			SecurityContextHolder.clearContext();
			internal.stop(0);
		}
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void rejectsUnauthorizedSchemaAccessAndUnregisteredTargets(boolean micro) throws Exception {
		try (AnnotationConfigApplicationContext context = controllerContext(service(micro, 1))) {
			AiApiSkillsController controller = context.getBean(AiApiSkillsController.class);
			authenticate("unrelated_permission");
			assertThatThrownBy(controller::services).isInstanceOf(AccessDeniedException.class);
			assertThatThrownBy(() -> controller.schema(micro ? "frame-upms-biz" : "local", request()))
				.isInstanceOf(AccessDeniedException.class);
			authenticate("knowledge_apiSkills_view");
			assertThatThrownBy(() -> controller.schema("http://127.0.0.1:1/private", request()))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessage("未知的接口文档服务");
		}
		finally {
			SecurityContextHolder.clearContext();
		}
	}

	@SuppressWarnings("unchecked")
	private AiApiSkillsServiceImpl service(boolean micro, int port) throws Exception {
		DiscoveryClient discovery = mock(DiscoveryClient.class);
		DefaultServiceInstance instance = new DefaultServiceInstance("upms-1", "frame-upms-biz", "127.0.0.1", port,
				false);
		instance.getMetadata().put("spring-doc", "admin");
		when(discovery.getServices()).thenReturn(List.of("frame-upms-biz", "no-docs"));
		when(discovery.getInstances("frame-upms-biz")).thenReturn(List.of(instance));
		ObjectProvider<DiscoveryClient> discoveryProvider = mock(ObjectProvider.class);
		when(discoveryProvider.getIfAvailable()).thenReturn(discovery);
		OpenApiWebMvcResource resource = mock(OpenApiWebMvcResource.class);
		when(resource.openapiJson(any(), eq("/api-skills/schema"), any())).thenReturn(DOCUMENT);
		ObjectProvider<OpenApiWebMvcResource> resourceProvider = mock(ObjectProvider.class);
		when(resourceProvider.getIfAvailable()).thenReturn(resource);
		AiApiSkillsServiceImpl service = new AiApiSkillsServiceImpl(discoveryProvider, resourceProvider,
				new ObjectMapper());
		ReflectionTestUtils.setField(service, "micro", micro);
		ReflectionTestUtils.setField(service, "applicationName", "frame-boot");
		return service;
	}

	private AnnotationConfigApplicationContext controllerContext(AiApiSkillsServiceImpl service) {
		AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
		context.register(MethodSecurity.class);
		context.registerBean(AiApiSkillsController.class, () -> new AiApiSkillsController(service));
		context.refresh();
		return context;
	}

	private MockHttpServletRequest request() {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/api-skills/schema");
		request.setContextPath("/admin");
		return request;
	}

	private void authenticate(String permission) {
		SecurityContextHolder.getContext()
			.setAuthentication(new UsernamePasswordAuthenticationToken("user", "unused",
					List.of(new SimpleGrantedAuthority(permission))));
	}

	@Configuration(proxyBeanMethods = false)
	@EnableMethodSecurity
	static class MethodSecurity {

		@Bean
		static AnnotationTemplateExpressionDefaults templateDefaults() {
			return new AnnotationTemplateExpressionDefaults();
		}

		@Bean(name = "pms")
		PermissionService permissionService() {
			return new PermissionService();
		}

	}

}
