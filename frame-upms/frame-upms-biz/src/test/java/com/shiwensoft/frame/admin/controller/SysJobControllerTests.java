package com.shiwensoft.frame.admin.controller;

import com.alibaba.cloud.nacos.NacosDiscoveryProperties;
import com.alibaba.nacos.api.exception.NacosException;
import com.shiwensoft.frame.admin.service.impl.JobServiceDirectoryImpl;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.job.service.JobManagementService;
import com.shiwensoft.frame.common.job.service.JobService;
import com.shiwensoft.frame.common.job.properties.JobProperties;
import com.shiwensoft.frame.common.security.service.FrameUser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.alibaba.nacos.api.naming.pojo.ListView;
import com.shiwensoft.frame.common.core.constant.SecurityConstants;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthentication;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SysJobControllerTests {

	private final DefaultListableBeanFactory beans = new DefaultListableBeanFactory();

	private final MockEnvironment environment = new MockEnvironment().withProperty("spring.application.name", "boot");

	@BeforeEach
	void login() {
		FrameUser user = mock(FrameUser.class);
		when(user.getTenantId()).thenReturn(1L);
		var token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "test-token", null, null);
		SecurityContextHolder.getContext().setAuthentication(new BearerTokenAuthentication(user, token, List.of()));
		TenantContextHolder.setTenantId(1L);
	}

	@AfterEach
	void logout() {
		SecurityContextHolder.clearContext();
		TenantContextHolder.clear();
	}

	private SysJobController manager() {
		var jobs = beans.getBeanProvider(JobManagementService.class);
		var directory = new JobServiceDirectoryImpl(jobs,
				beans.getBeanProvider(NacosDiscoveryProperties.class), environment);
		return new SysJobController(jobs, directory);
	}

	@Test
	void monolithListsAndUsesItsLocalExecutorOnlyWhenEnabled() throws Exception {
		environment.setProperty("spring.cloud.discovery.enabled", "false");
		NacosDiscoveryProperties discovery = mock(NacosDiscoveryProperties.class);
		beans.registerSingleton("discovery", discovery);
		MockMvcBuilders.standaloneSetup(manager())
			.build()
			.perform(get("/admin/job-manager/services").contextPath("/admin"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data").isEmpty());
		JobService jobs = mock(JobService.class);
		beans.registerSingleton("jobs", new JobManagementService(jobs));
		SysJobController manager = manager();
		assertEquals(List.of("boot"), manager.services().getData());
		manager.tasks("boot", "", null, 1, 20);
		verify(jobs).page(1L, "", null, 1, 20);
		verifyNoInteractions(discovery);
	}

	@Test
	void rejectsRequestTenantDifferentFromLoginTenant() {
		JobService jobs = mock(JobService.class);
		var management = new JobManagementService(jobs);
		TenantContextHolder.setTenantId(2L);
		assertThrows(AccessDeniedException.class, () -> management.logs("", "", "", 1, 20));
		verifyNoInteractions(jobs);
	}

	@Test
	void upmsDiscoversAndForwardsToAnEnabledInstance() throws Exception {
		NacosDiscoveryProperties discovery = mock(NacosDiscoveryProperties.class);
		beans.registerSingleton("discovery", discovery);
		NamingService registry = mock(NamingService.class);
		when(discovery.namingServiceInstance()).thenReturn(registry);
		when(discovery.getGroup()).thenReturn("test-group");
		Instance executor = new Instance();
		executor.setIp("127.0.0.1");
		executor.setMetadata(new HashMap<>(Map.of(JobProperties.MODE_METADATA, JobProperties.DB_SCHEDULER,
				JobProperties.PATH_METADATA, "/worker")));
		ListView<String> names = new ListView<>();
		names.setData(List.of("ai", "upms"));
		names.setCount(2);
		when(registry.getServicesOfServer(eq(1), anyInt(), eq("test-group"))).thenReturn(names);
		when(registry.selectInstances("ai", "test-group", true, true)).thenReturn(List.of(executor));
		when(registry.selectInstances("ai", "test-group", true, false)).thenReturn(List.of(executor));
		when(registry.selectInstances("upms", "test-group", true, true)).thenReturn(List.of(new Instance()));
		SysJobController manager = manager();
		assertEquals(List.of("ai"), manager.services().getData());
		AtomicInteger workerStatus = new AtomicInteger(200);
		HttpServer worker = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		worker.createContext("/worker/job-api/handlers", exchange -> {
			var headers = exchange.getRequestHeaders();
			boolean authenticated = "Bearer test-token".equals(headers.getFirst("Authorization"))
					&& "1".equals(headers.getFirst(CommonConstants.TENANT_ID))
					&& SecurityConstants.FROM_IN.equals(headers.getFirst(SecurityConstants.FEIGN_USER_AGENT));
			int status = authenticated ? workerStatus.get() : 403;
			String json = status == 200 ? "{\"code\":0,\"data\":[\"example\"]}"
					: "{\"code\":1,\"msg\":\"worker failure\"}";
			byte[] body = json.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "application/json");
			exchange.sendResponseHeaders(status, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		worker.start();
		try {
			executor.setPort(worker.getAddress().getPort());
			var mvc = MockMvcBuilders.standaloneSetup(manager).build();
			String handlersPath = "/admin/job-manager/services/ai/handlers";
			mvc.perform(get(handlersPath).contextPath("/admin"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data[0]").value("example"));
			for (int statusCode : List.of(403, 409, 424)) {
				workerStatus.set(statusCode);
				mvc.perform(get(handlersPath).contextPath("/admin"))
					.andExpect(status().is(statusCode))
					.andExpect(jsonPath("$.msg").value("worker failure"));
			}
			verify(registry).getServicesOfServer(eq(1), anyInt(), eq("test-group"));
			when(registry.getServicesOfServer(eq(1), anyInt(), eq("test-group")))
				.thenThrow(new NacosException(500, "registry offline"));
			mvc.perform(get("/admin/job-manager/services").contextPath("/admin"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value(1));
		}
		finally {
			worker.stop(0);
		}
	}

}
