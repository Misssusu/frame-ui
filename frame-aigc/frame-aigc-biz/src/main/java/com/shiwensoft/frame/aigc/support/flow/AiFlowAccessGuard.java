package com.shiwensoft.frame.aigc.support.flow;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.entity.AiFlowEntity;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;

import java.util.List;
import java.util.Objects;

/**
 * AI流程访问控制。
 *
 * @author frame
 * @date 2026-04-24
 */
public final class AiFlowAccessGuard {

	/** 画布试运行需要的流程编辑权限。 */
	public static final String FLOW_EDIT_PERMISSION = "knowledge_aiFlow_edit";

	private AiFlowAccessGuard() {
	}

	/**
	 * 校验是否允许使用请求携带的画布 DSL 试运行。
	 * <p>
	 * 画布 DSL 可能包含代码和 SQL 节点，只开放给有编辑权限的内部用户；外部访问密钥调用一律拒绝。
	 * </p>
	 * @param inner 是否为已登录内部用户调用
	 * @param accessKey 外部调用携带的安全密钥
	 * @param canEdit 当前用户是否具备流程编辑权限
	 * @throws FlowException 不满足画布试运行条件时抛出
	 */
	public static void assertCanvasExecutable(boolean inner, String accessKey, boolean canEdit) {
		if (!inner || StrUtil.isNotBlank(accessKey)) {
			throw FlowException.invalidFlow("画布试运行仅限已登录的内部用户");
		}
		if (!canEdit) {
			throw FlowException.invalidFlow("画布试运行需要流程编辑权限");
		}
	}

	/**
	 * 校验流程是否允许执行。
	 *
	 * @param flow 流程实体，不允许为空
	 * @param inner 是否为已登录内部用户调用
	 * @param userId 当前用户ID，外部调用时为空
	 * @param visibleUserIds 流程可见用户ID列表，空列表表示内部用户全部可见
	 * @param accessKey 外部调用携带的安全密钥
	 * @throws FlowException 流程不存在、无访问权限或安全密钥错误时抛出
	 */
	public static void assertExecutable(AiFlowEntity flow, boolean inner, Long userId, List<Long> visibleUserIds,
			String accessKey) {
		if (Objects.isNull(flow)) {
			throw FlowException.invalidFlow("未找到指定工作流");
		}

		if (inner) {
			assertInternalVisible(userId, visibleUserIds);
			return;
		}

		assertExternalAccessible(flow, accessKey);
	}

	/**
	 * 判断内部用户是否在流程可见范围内。
	 *
	 * @param userId 当前用户ID
	 * @param visibleUserIds 流程可见用户ID列表，空列表表示全部内部用户可见
	 * @return 当前用户可访问时返回 true
	 */
	static boolean canInternalAccess(Long userId, List<Long> visibleUserIds) {
		return CollUtil.isEmpty(visibleUserIds) || Objects.nonNull(userId) && visibleUserIds.contains(userId);
	}

	/**
	 * 校验外部调用是否满足访问密钥要求。
	 *
	 * @param flow 流程实体
	 * @param accessKey 外部调用携带的安全密钥
	 * @throws FlowException 安全密钥错误时抛出
	 */
	static void assertExternalAccessible(AiFlowEntity flow, String accessKey) {
		if (StrUtil.isNotBlank(flow.getPublicPassword()) && !StrUtil.equals(flow.getPublicPassword(), accessKey)) {
			throw FlowException.invalidApiKey("安全密钥错误，请先输入正确的【访问密码】");
		}
	}

	/**
	 * 校验内部用户可见范围。
	 *
	 * @param userId 当前用户ID
	 * @param visibleUserIds 流程可见用户ID列表
	 * @throws FlowException 当前用户不在可见范围内时抛出
	 */
	private static void assertInternalVisible(Long userId, List<Long> visibleUserIds) {
		if (!canInternalAccess(userId, visibleUserIds)) {
			throw FlowException.invalidFlow("无权访问此流程");
		}
	}

}
