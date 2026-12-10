package com.shiwensoft.frame.aigc.support.visibility;

import com.shiwensoft.frame.admin.api.entity.SysDept;
import com.shiwensoft.frame.admin.api.entity.SysPost;
import com.shiwensoft.frame.admin.api.entity.SysRole;
import com.shiwensoft.frame.admin.api.feign.RemoteUserService;
import com.shiwensoft.frame.aigc.dto.VisibilitySubject;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** 只从登录上下文或经过校验的用户服务获取组织归属。 */
@Component
@RequiredArgsConstructor
public class VisibilitySubjectResolver {

	private final RemoteUserService remoteUserService;

	/**
	 * 读取当前登录身份的人员、部门、岗位和角色归属。
	 * @return 不可变身份快照；未登录时返回匿名且无组织归属的快照
	 */
	public VisibilitySubject current() {
		var user = SecurityUtils.getUser();
		if (Objects.isNull(user))
			return new VisibilitySubject(null, List.of(), List.of(), List.of());
		List<Long> departments = new ArrayList<>(Objects.isNull(user.getDeptIds()) ? List.of() : user.getDeptIds());
		if (Objects.nonNull(user.getDeptId()))
			departments.add(user.getDeptId());
		return new VisibilitySubject(user.getId(), departments, user.getPostIds(), SecurityUtils.getRoleIds());
	}

	/**
	 * 获取当前租户下指定用户的身份；同租户当前用户复用登录上下文，其余通过用户服务查询并核对 ID。
	 * @param userId 用户 ID；null 返回匿名身份
	 * @return 不可变身份快照
	 * @throws IllegalStateException 用户不存在、用户服务返回失败或身份不匹配时抛出
	 */
	public VisibilitySubject forUser(Long userId) {
		if (Objects.isNull(userId))
			return new VisibilitySubject(null, List.of(), List.of(), List.of());
		if (Objects.nonNull(SecurityUtils.getUser()) && userId.equals(SecurityUtils.getUser().getId())
				&& Objects.equals(SecurityUtils.getUser().getTenantId(), TenantContextHolder.getTenantId())) {
			return current();
		}
		var users = remoteUserService.getUserById(List.of(userId));
		if (Objects.isNull(users) || !users.isOk() || Objects.isNull(users.getData()))
			throw new IllegalStateException("获取可见范围身份失败");
		var user = users.getData()
			.stream()
			.filter(item -> userId.equals(item.getUserId()))
			.findFirst()
			.orElseThrow(() -> new IllegalStateException("可见范围用户不存在"));
		var response = remoteUserService.info(user.getUsername());
		if (Objects.isNull(response) || !response.isOk() || Objects.isNull(response.getData())
				|| !Objects.equals(userId, response.getData().getUserId()))
			throw new IllegalStateException("获取可见范围身份失败");
		var info = response.getData();
		List<Long> departments = new ArrayList<>();
		if (Objects.nonNull(info.getDeptId()))
			departments.add(info.getDeptId());
		if (Objects.nonNull(info.getDeptList()))
			info.getDeptList().stream().map(SysDept::getDeptId).forEach(departments::add);
		return new VisibilitySubject(userId, departments,
				Objects.isNull(info.getPostList()) ? List.of()
						: info.getPostList().stream().map(SysPost::getPostId).toList(),
				Objects.isNull(info.getRoleList()) ? List.of()
						: info.getRoleList().stream().map(SysRole::getRoleId).toList());
	}

}
