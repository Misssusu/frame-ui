package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.dto.AiGenerateSkillsDTO;
import com.shiwensoft.frame.aigc.entity.AiApiSkills;
import com.shiwensoft.frame.aigc.mapper.AiApiSkillsMapper;
import com.shiwensoft.frame.aigc.service.AiApiSkillsService;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springdoc.webmvc.api.OpenApiWebMvcResource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.*;

/**
 * 接口技能服务实现：持久化接口描述、渲染技能内容，并从本应用或注册实例读取 OpenAPI。 文档能力复用 SpringDoc 与服务发现，调用方负责登录及业务权限校验。
 *
 * @author frame
 * @date 2026-03-23
 */
@Service
@RequiredArgsConstructor
public class AiApiSkillsServiceImpl extends ServiceImpl<AiApiSkillsMapper, AiApiSkills> implements AiApiSkillsService {

	private final ObjectProvider<DiscoveryClient> discoveryClient;

	private final ObjectProvider<OpenApiWebMvcResource> localOpenApi;

	private final ObjectMapper objectMapper;

	@Value("${security.micro:true}")
	private boolean micro;

	@Value("${spring.application.name:frame}")
	private String applicationName;

	/**
	 * {@inheritDoc}
	 */
	@Override
	public List<SchemaService> listServices() {
		if (!micro) {
			return List.of(new SchemaService("local", applicationName));
		}
		DiscoveryClient discovery = getDiscoveryClient();
		return discovery.getServices()
			.stream()
			.filter(id -> discovery.getInstances(id).stream().anyMatch(this::hasApiDocs))
			.sorted()
			.map(id -> new SchemaService(id, id))
			.toList();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Map<String, Object> getSchema(String serviceId, HttpServletRequest request) {
		try {
			if (!micro) {
				if (!"local".equals(serviceId)) {
					throw new IllegalArgumentException("未知的接口文档服务");
				}
				OpenApiWebMvcResource resource = localOpenApi.getIfAvailable();
				if (resource == null) {
					throw new IllegalStateException("接口文档未启用，请启用内部 springdoc.api-docs 后重试");
				}
				// 直接复用 SpringDoc，避免经由公网 Nginx；传当前路径以正确计算文档的 server URL。
				String resourcePath = request.getRequestURI().substring(request.getContextPath().length());
				return readSchema(resource.openapiJson(request, resourcePath, request.getLocale()));
			}

			DiscoveryClient discovery = getDiscoveryClient();
			if (!discovery.getServices().contains(serviceId)) {
				throw new IllegalArgumentException("未知的接口文档服务");
			}
			ServiceInstance instance = discovery.getInstances(serviceId)
				.stream()
				.filter(this::hasApiDocs)
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("服务暂无可用的接口文档实例"));
			// spring-doc 是外部路由前缀；服务内部使用固定文档路径，不经网关或公网入口。
			String url = instance.getUri().resolve("/v3/api-docs").toString();
			try (HttpResponse response = HttpRequest.get(url).timeout(10000).setFollowRedirects(false).execute()) {
				if (response.getStatus() != 200) {
					throw new IllegalStateException("读取服务接口文档失败，请确认内部文档端点已启用");
				}
				return readSchema(response.bodyBytes());
			}
		}
		catch (IOException ex) {
			throw new IllegalStateException("接口文档解析失败", ex);
		}
	}

	private DiscoveryClient getDiscoveryClient() {
		DiscoveryClient discovery = discoveryClient.getIfAvailable();
		if (discovery == null) {
			throw new IllegalStateException("服务发现未启用，无法加载接口文档服务");
		}
		return discovery;
	}

	private boolean hasApiDocs(ServiceInstance instance) {
		return StrUtil.isNotBlank(instance.getMetadata().get("spring-doc"));
	}

	private Map<String, Object> readSchema(byte[] bytes) throws IOException {
		Map<String, Object> schema = objectMapper.readValue(bytes, new TypeReference<>() {
		});
		if (schema == null || !(schema.get("openapi") instanceof String version) || !version.startsWith("3.")) {
			throw new IllegalStateException("服务未返回有效的 OpenAPI 文档");
		}
		return schema;
	}

	@Override
	public AiApiSkills getByMethodAndPath(String method, String path) {
		return this.getOne(
				Wrappers.<AiApiSkills>lambdaQuery().eq(AiApiSkills::getMethod, method).eq(AiApiSkills::getPath, path));
	}

	@Override
	public Map<String, AiApiSkills> batchGetByMethodAndPath(List<Map<String, String>> requests) {
		Map<String, AiApiSkills> result = new HashMap<>();
		if (requests == null || requests.isEmpty()) {
			return result;
		}

		Set<String> methods = new HashSet<>();
		Set<String> paths = new HashSet<>();
		Set<String> requestKeys = new HashSet<>();

		for (Map<String, String> request : requests) {
			String method = request.get("method");
			String path = request.get("path");

			if (StrUtil.isNotBlank(method) && StrUtil.isNotBlank(path)) {
				methods.add(method);
				paths.add(path);
				requestKeys.add(buildEndpointKey(method, path));
			}
		}

		if (methods.isEmpty() || paths.isEmpty()) {
			return result;
		}

		List<AiApiSkills> skillsList = this.list(Wrappers.<AiApiSkills>lambdaQuery()
			.in(AiApiSkills::getMethod, methods)
			.in(AiApiSkills::getPath, paths));

		for (AiApiSkills skills : skillsList) {
			String key = buildEndpointKey(skills.getMethod(), skills.getPath());
			if (requestKeys.contains(key)) {
				result.put(key, skills);
			}
		}

		return result;
	}

	@Override
	public boolean saveOrUpdateByMethodAndPath(AiApiSkills apiSkills) {
		AiApiSkills existing = getByMethodAndPath(apiSkills.getMethod(), apiSkills.getPath());

		if (existing != null) {
			apiSkills.setId(existing.getId());
			return this.updateById(apiSkills);
		}

		return this.save(apiSkills);
	}

	@Override
	public boolean deleteByMethodAndPath(String method, String path) {
		return this.remove(
				Wrappers.<AiApiSkills>lambdaQuery().eq(AiApiSkills::getMethod, method).eq(AiApiSkills::getPath, path));
	}

	@Override
	public String generateSkillsMarkdown(AiGenerateSkillsDTO request) {
		if (request.getEndpoints() == null || request.getEndpoints().isEmpty()) {
			return StrUtil.EMPTY;
		}

		// 前端已完成描述合并、参数展平、CURL 生成，后端只做函数名生成 + 模板渲染
		List<Map<String, Object>> endpointModels = request.getEndpoints().stream().map(ep -> {
			Map<String, Object> model = new LinkedHashMap<>();
			model.put("functionName", buildFunctionName(ep.getMethod(), ep.getPath()));
			model.put("method", ep.getMethod().toUpperCase());
			model.put("path", ep.getPath());
			model.put("description", StrUtil.blankToDefault(ep.getSummary(), ep.getPath()));
			model.put("curl", ep.getCurl());
			model.put("params", ep.getParams());
			return model;
		}).toList();

		return PromptBuilder.render("skill-generator", Map.of("endpoints", endpointModels));
	}

	/**
	 * 生成驼峰函数名：GET /admin/user/page → getUserPage
	 */
	private String buildFunctionName(String method, String path) {
		String[] parts = path.split("/");
		StringBuilder sb = new StringBuilder(method.toLowerCase());
		for (String part : parts) {
			if (StrUtil.isBlank(part) || part.startsWith("{"))
				continue;
			sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
		}
		return sb.toString();
	}

	private String buildEndpointKey(String method, String path) {
		return method + StrUtil.COLON + path;
	}

}
