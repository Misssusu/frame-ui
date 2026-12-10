package com.shiwensoft.frame.flow.service;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.shiwensoft.frame.flow.constant.NodeTypeEnum;
import com.shiwensoft.frame.flow.constant.ProcessInstanceConstant.FormPermClass;
import com.shiwensoft.frame.flow.dto.FormPermissionConfig;
import com.shiwensoft.frame.flow.dto.Node;
import com.shiwensoft.frame.flow.dto.ProcessNodeRecordAssignUserParamDto;
import com.shiwensoft.frame.flow.entity.Process;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** 同步查询动态表单权限；调用失败时不回退、不重试，也不修改静态配置。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FormPermissionService {

	private final ObjectMapper objectMapper;

	/**
	 * 校验已启用的 REST 权限地址；未配置或未启用时跳过校验。
	 * @param config 节点 REST 权限配置，可为 null
	 * @throws IllegalArgumentException 地址不是完整 HTTP(S) URL，或含账号、片段时抛出
	 */
	public static void validateConfig(FormPermissionConfig config) {
		if (Objects.isNull(config) || !Boolean.TRUE.equals(config.getEnabled())) return;
		try {
			URI uri = URI.create(StrUtil.trim(config.getUrl()));
			if ((!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme()))
					|| StrUtil.isBlank(uri.getHost()) || Objects.nonNull(uri.getUserInfo())
					|| Objects.nonNull(uri.getFragment())) {
				throw new IllegalArgumentException();
			}
		}
		catch (Exception exception) {
			throw new IllegalArgumentException("REST 表单权限地址必须是完整的 HTTP(S) URL，且不能包含账号或片段");
		}
	}

	/**
	 * 同步查询字段权限并覆盖静态权限副本，未返回的字段保持静态值，抄送编辑权限转为只读。
	 * 未启用 REST 或使用自定义业务表单时返回静态权限副本；失败不重试、不回退。
	 * @param node 当前节点及其 REST 配置，不可为 null
	 * @param process 提供流程标识、表单配置和合法字段的流程定义，不可为 null
	 * @param staticPermissions 静态权限，可为 null；原映射不会被修改
	 * @param context 当前用户和表单数据上下文，不可为 null；尚未生成的实例、任务标识可为空
	 * @return 合并后的独立权限映射，不为 null
	 * @throws IllegalStateException 地址、外部请求、响应或表单元数据无效时阻止表单加载
	 */
	public Map<String, String> resolve(Node node, Process process, Map<String, String> staticPermissions,
			ProcessNodeRecordAssignUserParamDto context) {
		Map<String, String> permissions = new HashMap<>();
		if (Objects.nonNull(staticPermissions)) permissions.putAll(staticPermissions);
		FormPermissionConfig config = node.getFormPermissionConfig();
		if (Objects.isNull(config) || !Boolean.TRUE.equals(config.getEnabled())) return permissions;
		String requestId = UUID.randomUUID().toString();
		try {
			if (StrUtil.isNotBlank(process.getFormConfig())
					&& objectMapper.readTree(process.getFormConfig()).path("formType").asInt() == 20) {
				return permissions;
			}
			validateConfig(config);
			// 沿用任务完成 WebHook 的字段与类型，不伪造任务完成类型或审批意见。
			ObjectNode payload = objectMapper.createObjectNode();
			payload.put("flowId", process.getFlowId());
			payload.put("processDefinitionId", context.getProcessDefinitionId());
			payload.put("processInstanceId", context.getProcessInstanceId());
			payload.put("nodeId", node.getId());
			payload.put("nodeName", node.getName());
			payload.put("taskId", context.getTaskId());
			payload.put("executionId", context.getExecutionId());
			payload.put("userId", context.getUserId());
			payload.put("data", context.getData());
			payload.put("localData", context.getLocalData());
			try (HttpResponse response = HttpRequest.post(config.getUrl().trim())
				.header("X-Flow-Event-Id", requestId)
				.header("Idempotency-Key", requestId)
				.body(objectMapper.writeValueAsString(payload))
				.timeout(10000)
				.setFollowRedirects(false)
				.execute()) {
				if (response.getStatus() < 200 || response.getStatus() >= 300) {
					throw new IllegalStateException("HTTP " + response.getStatus());
				}
				JsonNode result = objectMapper.readTree(response.body());
				if (Objects.isNull(result) || !result.path("code").isIntegralNumber() || result.path("code").asLong() != 0
						|| !result.path("data").isObject()) {
					throw new IllegalStateException("响应必须为成功的 R<Map<String, String>>");
				}
				Set<String> fields = new HashSet<>();
				collectFields(objectMapper.readTree(process.getFormItems()), fields);
				var entries = result.get("data").fields();
				while (entries.hasNext()) {
					var entry = entries.next();
					JsonNode value = entry.getValue();
					if (!fields.contains(entry.getKey()) || !value.isTextual()
							|| !Set.of(FormPermClass.EDIT, FormPermClass.READ, FormPermClass.HIDE).contains(value.textValue())) {
						throw new IllegalStateException("响应包含未知字段或非法权限值");
					}
					permissions.put(entry.getKey(), value.textValue());
				}
			}
			if (NodeTypeEnum.CC.getValue().equals(node.getType())) {
				permissions.replaceAll((field, permission) -> FormPermClass.EDIT.equals(permission) ? FormPermClass.READ
						: permission);
			}
			return permissions;
		}
		catch (Exception exception) {
			// 不记录业务数据、接口响应或 URL 中可能携带的凭据。
			log.warn("REST 表单权限加载失败，请求 {}，流程 {}，节点 {}，原因 {}", requestId, process.getFlowId(), node.getId(),
					exception.getClass().getSimpleName());
			throw new IllegalStateException("表单权限加载失败，无法填写或办理");
		}
	}

	private void collectFields(JsonNode items, Set<String> fields) {
		if (Objects.isNull(items) || !items.isArray()) return;
		for (JsonNode item : items) {
			String field = item.path("field").asText();
			if (StrUtil.isNotBlank(field)) fields.add(field);
			collectFields(item.get("children"), fields);
		}
	}

}
