package com.shiwensoft.frame.aigc.support.chatrisk;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.admin.api.feign.RemoteUserService;
import com.shiwensoft.frame.aigc.dto.*;
import com.shiwensoft.frame.aigc.mapper.AiChatRiskConfigMapper;
import com.shiwensoft.frame.aigc.support.visibility.VisibilitySubjectResolver;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** 聊天风控的配置读写、白名单匹配和只读预览。每请求读库一次，不保留实例级缓存。 */
@Service
@RequiredArgsConstructor
public class ChatRiskConfigService {

	private final AiChatRiskConfigMapper mapper;
	private final VisibilitySubjectResolver subjectResolver;
	private final RemoteUserService remoteUserService;
	private final Validator validator;

	public ChatRiskConfigDTO current() {
		var row = mapper.find(tenantId());
		if (Objects.nonNull(row)) {
			ChatRiskConfigDTO config = JSONUtil.toBean(row.getConfigJson(), ChatRiskConfigDTO.class);
			config.setTenantId(row.getTenantId());
			config.setVersion(row.getVersion());
			validate(config);
			return config;
		}
		// 未保存在线配置的租户使用固定初始值，后续配置统一由管理端维护。
		ChatRiskConfigDTO config = new ChatRiskConfigDTO();
		config.setTenantId(tenantId());
		config.setVersion(0);
		config.setEnabled(false);
		config.setNoLimitUsernames(new ArrayList<>());
		config.setWhitelist(new ArrayList<>());
		return config;
	}

	public ChatRiskConfigDTO save(ChatRiskConfigDTO request) {
		validate(request);
		Long tenantId = tenantId();
		checkConfigTenant(request);
		ChatRiskConfigDTO next = JSONUtil.toBean(JSONUtil.toJsonStr(request), ChatRiskConfigDTO.class);
		next.setNoLimitUsernames(next.getNoLimitUsernames().stream().map(String::trim).distinct().toList());
		next.setVersion(Math.addExact(request.getVersion(), 1));
		String json = JSONUtil.toJsonStr(next);
		String username = Objects.requireNonNull(SecurityUtils.getUser(), "请先登录").getUsername();
		try {
			int changed = request.getVersion() == 0 ? mapper.create(tenantId, json, username)
					: mapper.update(tenantId, request.getVersion(), json, username);
			if (changed != 1) throw conflict();
		}
		catch (DuplicateKeyException ex) {
			throw conflict();
		}
		return next;
	}

	/** 仅信任认证身份或服务端恢复的内部身份，不使用客户端 userId 授予豁免。 */
	public boolean isWhitelisted(ChatRiskConfigDTO config, ChatMessageContext context) {
		var user = SecurityUtils.getUser();
		if (Objects.isNull(user)) {
			return Objects.nonNull(context.getRiskSubject())
					&& Objects.equals(config.getTenantId(), tenantId())
					&& Objects.nonNull(whitelistReason(config, context.getRiskSubject(), context.getUsername()));
		}
		if (!Objects.equals(user.getTenantId(), tenantId())) return false;
		return Objects.nonNull(whitelistReason(config, subjectResolver.current(), user.getUsername()));
	}

	public ChatRiskPreviewResult preview(ChatRiskPreviewDTO request) {
		validate(request);
		var config = request.getConfig();
		checkConfigTenant(config);
		List<String> path = new ArrayList<>(List.of("request"));
		if (!config.getEnabled()) return allow(path, "总开关已关闭，跳过全部聊天风控。");
		path.add("whitelist");
		boolean internal = "internal".equals(request.getSource());
		if (internal) {
			if (Objects.isNull(request.getUserId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择预览人员");
			// 查询当前租户的真实用户，不能让客户端自行声明部门、岗位或角色。
			var users = remoteUserService.getUserById(List.of(request.getUserId()));
			if (Objects.isNull(users) || !users.isOk() || Objects.isNull(users.getData()))
				throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "读取预览人员失败");
			var user = users.getData().stream()
				.filter(item -> request.getUserId().equals(item.getUserId()) && tenantId().equals(item.getTenantId()))
				.findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "预览人员不属于当前租户或已删除"));
			String reason = whitelistReason(config, subjectResolver.forUser(user.getUserId()), user.getUsername());
			if (Objects.nonNull(reason)) return allow(path, "命中" + reason + "，跳过全部聊天风控。");
		}
		path.add("sensitive");
		if (config.getSensitiveWord() && request.getSensitiveHit())
			return new ChatRiskPreviewResult(false, config.getSensitiveMsg(), path, "命中模拟敏感词。");
		path.add("source");
		path.add(internal ? "user" : "ip");
		if (request.getCount() > config.getTimes())
			return new ChatRiskPreviewResult(false, config.getErrorMsg(), path, "已调用次数大于当前阈值。");
		return allow(path, "已调用次数未超过当前阈值。");
	}

	String whitelistReason(ChatRiskConfigDTO config, VisibilitySubject subject, String username) {
		if (Objects.isNull(subject.userId())) return null;
		for (var entry : config.getWhitelist()) {
			if (subject.matches(entry.getType(), entry.getId())) {
				String type = switch (entry.getType()) {
					case "user" -> "人员";
					case "dept" -> "部门";
					case "post" -> "岗位";
					case "role" -> "角色";
					default -> throw new IllegalArgumentException("不支持的白名单类型");
				};
				return type + "白名单「" + entry.getName() + "」";
			}
		}
		return StrUtil.isNotBlank(username) && config.getNoLimitUsernames().contains(username)
				? "原有用户名白名单「" + username + "」" : null;
	}

	private ChatRiskPreviewResult allow(List<String> path, String reason) {
		path.add("allow");
		return new ChatRiskPreviewResult(true, "允许调用", path, reason);
	}

	private Long tenantId() {
		Long tenantId = TenantContextHolder.getTenantId();
		if (Objects.isNull(tenantId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "缺少租户上下文");
		var user = SecurityUtils.getUser();
		if (Objects.nonNull(user) && !Objects.equals(tenantId, user.getTenantId()))
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "登录身份与租户不一致");
		return tenantId;
	}

	private void checkConfigTenant(ChatRiskConfigDTO config) {
		if (!tenantId().equals(config.getTenantId()))
			throw new ResponseStatusException(HttpStatus.CONFLICT, "租户已切换，请重新加载配置");
	}

	private void validate(Object value) {
		var violations = validator.validate(value);
		if (!violations.isEmpty()) throw new ConstraintViolationException(violations);
	}

	private ResponseStatusException conflict() {
		return new ResponseStatusException(HttpStatus.CONFLICT, "配置已被其他人修改，请重新加载后再保存");
	}

}
