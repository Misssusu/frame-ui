package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import com.yomahub.liteflow.core.NodeBooleanComponent;

/**
 * Switch 分支守卫组件。
 * <p>
 * 用于在 LiteFlow 的 IF 表达式中判断当前 switch 是否命中了指定分支端口。
 * tag 格式固定为 {@code switchNodeId:portIndex}。
 *
 * @author frame
 * @date 2026/04/20
 */
@LiteflowComponent(AiFlowNodeConstants.SWITCH_BRANCH_GUARD)
public class SwitchBranchGuardCmp extends NodeBooleanComponent {

	/**
	 * 判断当前分支是否应执行。
	 *
	 * @return true 表示放行
	 */
	@Override
	public boolean processBoolean() {
		AiFlowContext context = this.getContextBean(AiFlowContext.class);
		return shouldRunBranch(context, this.getTag());
	}

	/**
	 * 根据上下文与 tag 判断分支是否命中。
	 *
	 * @param context 流程上下文
	 * @param tag     守卫 tag
	 * @return true 表示允许执行
	 */
	static boolean shouldRunBranch(AiFlowContext context, String tag) {
		String[] parts = parseGuardTag(tag);
		String switchNodeId = parts[0];
		int portIndex = Integer.parseInt(parts[1]);
		return context != null && context.hasBranchStatus(switchNodeId, portIndex);
	}

	/**
	 * 解析守卫 tag。
	 *
	 * @param tag 守卫 tag
	 * @return 解析结果
	 */
	private static String[] parseGuardTag(String tag) {
		if (tag == null || !tag.contains(":")) {
			throw new IllegalArgumentException("Switch 分支守卫 tag 格式无效: " + tag);
		}
		String[] parts = tag.split(":", 2);
		if (parts[0].isBlank() || parts[1].isBlank()) {
			throw new IllegalArgumentException("Switch 分支守卫 tag 格式无效: " + tag);
		}
		return parts;
	}

}
