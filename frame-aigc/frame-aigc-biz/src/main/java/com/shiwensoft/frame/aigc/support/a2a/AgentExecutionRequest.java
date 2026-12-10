package com.shiwensoft.frame.aigc.support.a2a;

import lombok.Builder;
import lombok.Getter;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentSnapshot;

import java.time.Duration;
import java.util.List;

/** 单次 Agent 执行请求。 */
@Getter
@Builder(toBuilder = true)
public class AgentExecutionRequest {

	private final AgentScenario scenario;

	/** 超级模式使用会话 ID。 */
	private final String contextId;

	/** 当前聊天消息的账单关联键，后台任务留空。 */
	private final Long messageKey;

	/** 后台任务的归属用户名；交互请求优先使用登录用户的 username。 */
	private final String username;

	/** 无业务会话 ID 的临时聊天在本轮完成后释放会话游标，保留用户容器。 */
	private final boolean closeAfterTurn;

	/** 当前回合已解析的企业模型；未指定时沿用 Agent 部署配置。 */
	private final AiModelEntity model;

	private final String scenarioInstruction;

	private final String userPrompt;

	/** 超级模式当前回合可用的技能。 */
	@Builder.Default
	private final List<AiSkillsEntity> skills = List.of();

	/** 当前会话的附件快照；执行前同步到 Agent 工作区。 */
	@Builder.Default
	private final AttachmentSnapshot attachments = AttachmentSnapshot.empty();

	/** 可覆盖场景默认 prompt 超时。 */
	private final Duration timeout;
}
