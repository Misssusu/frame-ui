package com.shiwensoft.frame.aigc.dto;

import java.io.Serializable;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * 服务端确定的不可变身份快照，不接受客户端提交；部门只匹配直接归属。
 *
 * @param userId 用户 ID；null 表示匿名
 * @param deptIds 部门 ID；null 按空列表处理
 * @param postIds 岗位 ID；null 按空列表处理
 * @param roleIds 角色 ID；null 按空列表处理
 */
public record VisibilitySubject(Long userId, List<Long> deptIds, List<Long> postIds,
		List<Long> roleIds) implements Serializable {
	/**
	 * 复制组织归属列表，移除 null 元素并去重。
	 * @param userId 用户 ID；null 表示匿名
	 * @param deptIds 部门 ID 列表，可为 null
	 * @param postIds 岗位 ID 列表，可为 null
	 * @param roleIds 角色 ID 列表，可为 null
	 */
	public VisibilitySubject {
		deptIds = copy(deptIds);
		postIds = copy(postIds);
		roleIds = copy(roleIds);
	}

	private static List<Long> copy(Collection<Long> ids) {
		return Objects.isNull(ids) ? List.of() : ids.stream().filter(Objects::nonNull).distinct().toList();
	}

	/**
	 * 按主体类型匹配 ID，不跨类型匹配相同数值。
	 * @param type user、dept、post 或 role；null 或未知类型不匹配
	 * @param id 主体 ID；null 不匹配
	 * @return 当前身份是否包含该主体
	 */
	public boolean matches(String type, Long id) {
		if (Objects.isNull(type) || Objects.isNull(id))
			return false;
		return switch (type) {
			case "user" -> id.equals(userId);
			case "dept" -> deptIds.contains(id);
			case "post" -> postIds.contains(id);
			case "role" -> roleIds.contains(id);
			default -> false;
		};
	}
}
