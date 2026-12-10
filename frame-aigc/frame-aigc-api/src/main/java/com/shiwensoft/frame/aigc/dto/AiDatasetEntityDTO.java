package com.shiwensoft.frame.aigc.dto;

import java.util.Objects;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * AI知识库实体数据传输对象
 * <p>
 * 继承自AiDatasetEntity，扩展了可见用户列表功能
 *
 * @author frame
 * @date 2025/06/06
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AiDatasetEntityDTO extends AiDatasetEntity {

	/**
	 * 可见主体列表。更新时 null 保留原配置，空列表解除限制。
	 */
	private List<VisibleUser> visibleUsers;

	/**
	 * 可见用户信息类
	 * <p>
	 * 定义了有权限访问知识库的用户或组织的基本信息
	 *
	 * @author frame
	 * @date 2025/06/06
	 */
	@Data
	public static class VisibleUser {

		/**
		 * 主体类型：user（人员）、dept（部门）、post（岗位）、role（角色）。
		 */
		private String type;

		/**
		 * 用户/部门/角色的唯一标识
		 */
		private Long id;

		/**
		 * 用户/部门/角色的名称
		 */
		private String name;

		/**
		 * 用户/部门/角色的头像URL
		 */
		private String avatar;

		/**
		 * 校验可见主体并将缺省类型补为 user；不修改 ID 和名称。
		 * @throws IllegalArgumentException 类型不支持、ID 为空或非正数、名称超过 255 字符时抛出
		 */
		public void validate() {
			if (Objects.isNull(type))
				type = "user";
			if (!List.of("user", "dept", "post", "role").contains(type) || Objects.isNull(id) || id <= 0) {
				throw new IllegalArgumentException("可见范围类型或ID无效");
			}
			if (Objects.nonNull(name) && name.length() > 255)
				throw new IllegalArgumentException("可见范围名称过长");
		}

	}

}
