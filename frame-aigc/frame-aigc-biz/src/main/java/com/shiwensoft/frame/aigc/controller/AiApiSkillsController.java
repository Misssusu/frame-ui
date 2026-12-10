package com.shiwensoft.frame.aigc.controller;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.dto.AiGenerateSkillsDTO;
import com.shiwensoft.frame.aigc.entity.AiApiSkills;
import com.shiwensoft.frame.aigc.service.AiApiSkillsService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 接口技能控制器：管理接口描述与技能生成，并经业务权限校验提供内部 OpenAPI 文档。 文档来源和服务标识校验由 {@link AiApiSkillsService}
 * 负责，不开放任意 URL 转发。
 *
 * @author frame
 * @date 2026-03-23
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api-skills")
@Tag(description = "api-skills", name = "API接口描述管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiApiSkillsController {

	private final AiApiSkillsService aiApiSkillsService;

	/**
	 * 查询可用于接口技能的文档服务，调用者须具有 knowledge_apiSkills_view 权限。
	 * @return 包装后的服务列表；单体返回 local，微服务无可用文档服务时返回空列表
	 * @throws IllegalStateException 微服务模式未启用服务发现
	 * @throws RuntimeException 注册中心查询失败
	 * @see AiApiSkillsService#listServices()
	 */
	@Operation(summary = "查询接口文档服务")
	@GetMapping("/services")
	@HasPermission("knowledge_apiSkills_view")
	public R<List<AiApiSkillsService.SchemaService>> services() {
		return R.ok(aiApiSkillsService.listServices());
	}

	/**
	 * 读取指定服务的 OpenAPI 文档，调用者须具有 knowledge_apiSkills_view 权限。
	 * @param serviceId 必填服务标识：单体使用 local，微服务使用服务列表返回的 id，不接受 URL
	 * @param request 非空的当前 HTTP 请求，用于单体文档的地址与语言计算
	 * @return 包装后的完整 OpenAPI 文档，保留原有 paths、components 和 servers
	 * @throws IllegalArgumentException 服务标识未知或没有可用文档实例
	 * @throws IllegalStateException 服务发现或文档未启用、文档响应非 200、解析失败或格式无效
	 * @throws RuntimeException 注册中心查询或内部 HTTP 通信失败
	 * @see AiApiSkillsService#getSchema(String, HttpServletRequest)
	 */
	@Operation(summary = "读取接口文档")
	@GetMapping("/schema")
	@HasPermission("knowledge_apiSkills_view")
	public R<Map<String, Object>> schema(@RequestParam String serviceId, HttpServletRequest request) {
		return R.ok(aiApiSkillsService.getSchema(serviceId, request));
	}

	/**
	 * 查询单个接口描述
	 * @param method HTTP方法
	 * @param path 接口路径
	 * @return 接口描述
	 */
	@Operation(summary = "查询单个接口描述", description = "根据method和path查询接口描述")
	@GetMapping("/{method}/{path}")
	@HasPermission("knowledge_apiSkills_view")
	public R<AiApiSkills> getByMethodAndPath(@PathVariable String method, @PathVariable String path) {
		// URL解码path参数（因为path可能包含/）
		String decodedPath = StrUtil.replace(path, "~", "/");
		AiApiSkills description = aiApiSkillsService.getByMethodAndPath(method, decodedPath);
		return R.ok(description);
	}

	/**
	 * 批量查询接口描述
	 * @param requests 请求列表，格式：[{"method":"GET","path":"/admin/user/page"}]
	 * @return Map<"method:path", AiApiDescription>
	 */
	@Operation(summary = "批量查询接口描述", description = "批量查询多个接口的描述")
	@PostMapping("/batch")
	@HasPermission("knowledge_apiSkills_view")
	public R<Map<String, AiApiSkills>> batchGet(@RequestBody List<Map<String, String>> requests) {
		Map<String, AiApiSkills> result = aiApiSkillsService.batchGetByMethodAndPath(requests);
		return R.ok(result);
	}

	/**
	 * 保存或更新接口描述
	 * @param apiDescription 接口描述
	 * @return 是否成功
	 */
	@Operation(summary = "保存或更新接口描述", description = "保存或更新接口描述（upsert）")
	@PutMapping
	@SysLog("保存或更新接口描述")
	@HasPermission("knowledge_apiSkills_edit")
	public R<Boolean> saveOrUpdate(@RequestBody AiApiSkills apiDescription) {
		return R.ok(aiApiSkillsService.saveOrUpdateByMethodAndPath(apiDescription));
	}

	/**
	 * 删除接口描述
	 * @param method HTTP方法
	 * @param path 接口路径
	 * @return 是否成功
	 */
	@Operation(summary = "删除接口描述", description = "根据method和path删除接口描述")
	@DeleteMapping("/{method}/{path}")
	@SysLog("删除接口描述")
	@HasPermission("knowledge_apiSkills_del")
	public R<Boolean> delete(@PathVariable String method, @PathVariable String path) {
		// URL解码path参数
		String decodedPath = StrUtil.replace(path, "~", "/");
		return R.ok(aiApiSkillsService.deleteByMethodAndPath(method, decodedPath));
	}

	/**
	 * 生成 Skills Markdown 文档
	 * @param request 接口列表 + OpenAPI components + baseUrl
	 * @return 渲染后的 Markdown 字符串
	 */
	@Operation(summary = "生成 Skills Markdown", description = "根据选中接口生成适配 Claude Skill 格式的 Markdown")
	@PostMapping("/generate-skills")
	@HasPermission("knowledge_apiSkills_view")
	public R<String> generateSkills(@RequestBody AiGenerateSkillsDTO request) {
		return R.ok(aiApiSkillsService.generateSkillsMarkdown(request));
	}

}
