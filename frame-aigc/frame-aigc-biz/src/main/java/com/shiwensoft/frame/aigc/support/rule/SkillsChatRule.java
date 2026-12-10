package com.shiwensoft.frame.aigc.support.rule;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.aigc.support.a2a.AgentExecutionFacade;
import com.shiwensoft.frame.aigc.support.a2a.AgentExecutionRequest;
import com.shiwensoft.frame.aigc.support.a2a.AgentMessageMapper;
import com.shiwensoft.frame.aigc.support.a2a.AgentScenario;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentException;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentSnapshot;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Skill 超级模式聊天规则实现。
 * <p>
 * 保持现有 {@code skillsCLIChat} Bean 不变，通过 OpenCode 调用 username 对应的 AIO 容器，
 * 同一用户复用容器和固定工作区，各业务会话维护独立的对话上下文。
 * </p>
 *
 * @author frame
 * @date 2026/04/16
 */
@Component("skillsCLIChat")
@RequiredArgsConstructor
public class SkillsChatRule implements ChatRule {

    private final AgentExecutionFacade agentExecutionFacade;

    private final AgentMessageMapper agentMessageMapper;

    private final AiSkillsService aiSkillsService;

    private final SkillAttachmentWorkspaceService attachmentWorkspaceService;

    private final ModelProvider modelProvider;

    /**
     * 处理超级模式 Skill 聊天请求。
     * <p>
     * 在当前租户下解析 {@code chatMessageDTO.modelName}：
     * 空白则使用默认聊天模型；非空必须命中平台别名或原始模型名，且模型名、Base URL、API Key 均不能为空。
     * 解析失败返回单条错误消息且不启动 Agent。模型配置交给用户执行容器。
     *
     * @param chatMessageDTO 聊天上下文，包含任务说明、会话 ID、可选模型名、技能与附件，不能为 {@code null}
     * @return AI 响应结果流；任务说明为空、技能/附件无效或所选模型不可用时为单条错误消息
     */
    @Override
    public Flux<AiMessageResultDTO> process(ChatMessageDTO chatMessageDTO) {
        if (StrUtil.isBlank(chatMessageDTO.getContent())) {
            return Flux.just(new AiMessageResultDTO("请输入任务说明"));
        }
        AttachmentSnapshot attachments;
        try {
            attachments = attachmentWorkspaceService.resolve(chatMessageDTO);
        } catch (SkillAttachmentException exception) {
            return Flux.just(new AiMessageResultDTO(exception.getMessage()));
        }

        SkillSelection selection = resolveSkillSelection(chatMessageDTO);
        if (StrUtil.isNotBlank(selection.errorMessage())) {
            return Flux.just(new AiMessageResultDTO(selection.errorMessage()));
        }

        AiModelEntity model = resolveModel(chatMessageDTO.getModelName());
        if (model == null) {
            return Flux.just(new AiMessageResultDTO("所选模型不可用，请检查模型名、Base URL 和 API Key"));
        }

        boolean ephemeral = StrUtil.isBlank(chatMessageDTO.getConversationId());
        String contextId = ephemeral ? IdUtil.fastSimpleUUID() : chatMessageDTO.getConversationId();
        AgentExecutionRequest request = AgentExecutionRequest.builder()
                .scenario(AgentScenario.SUPER_AGENT)
                .closeAfterTurn(ephemeral)
                .contextId(contextId)
                .messageKey(chatMessageDTO.getMessageKey())
                .model(model)
                .scenarioInstruction("完成用户任务；可使用已导出的 Skill、读写本会话工作区、执行命令及访问网络；不得尝试访问其他用户或宿主机文件。")
                .userPrompt(buildUserPrompt(chatMessageDTO, selection, attachments))
                .skills(selection.skills())
                .attachments(attachments)
                .build();
        Flux<AiMessageResultDTO> result = agentExecutionFacade.execute(request).map(agentMessageMapper::toDto);
        // 工具长时间无输出时仍写入 SSE，使连接断开能及时触发上游取消和容器回收。
        return result.publish(shared -> shared.mergeWith(Flux.interval(Duration.ofSeconds(5))
                .map(ignored -> new AiMessageResultDTO())
                .takeUntilOther(shared.ignoreElements())));
    }

    /**
     * 在调用线程按当前租户解析 OpenCode 执行模型。
     * @param modelRef 请求中的模型别名或原始模型名，空白表示默认聊天模型
     * @return 已校验的企业模型；所选模型不可用时返回 {@code null}
     */
    private AiModelEntity resolveModel(String modelRef) {
        AiModelEntity model = modelProvider.resolveRuntimeModel(modelRef, ModelTypeEnums.CHAT);
        if (model == null || StrUtil.hasBlank(model.getModelName(), model.getBaseUrl(), model.getApiKey())
                || (StrUtil.isNotBlank(modelRef)
                && !StrUtil.equalsAny(modelRef, model.getName(), model.getModelName()))) {
            return null;
        }
        return model;
    }

    /**
     * 解析当前请求中的 Skill 选择信息。
     *
     * @param chatMessageDTO 聊天请求
     * @return 技能解析结果
     */
    private SkillSelection resolveSkillSelection(ChatMessageDTO chatMessageDTO) {
        String skillIdStr = chatMessageDTO.getExtDetails().getSkillId();

        if (StrUtil.isBlank(skillIdStr)) {
            List<AiSkillsEntity> enabledSkills = aiSkillsService.list(Wrappers.<AiSkillsEntity>lambdaQuery()
                    .eq(AiSkillsEntity::getSkillEnabled, YesNoEnum.YES.getCode()));
            if (enabledSkills.isEmpty()) {
                return SkillSelection.error("暂无可用的 Skill，请先在技能管理中启用技能");
            }
            return SkillSelection.of(enabledSkills, false);
        }

        try {
            List<Long> skillIds = StrUtil.splitTrim(skillIdStr, StrUtil.COMMA).stream()
                    .map(Long::parseLong)
                    .toList();
            List<AiSkillsEntity> skills = aiSkillsService.listByIds(skillIds).stream()
                    .filter(s -> YesNoEnum.YES.getCode().equals(s.getSkillEnabled()))
                    .toList();
            if (skills.isEmpty()) {
                return SkillSelection.error("未找到可用的 Skill 配置，请检查技能是否已启用");
            }
            return SkillSelection.of(skills, true);
        } catch (NumberFormatException e) {
            return SkillSelection.error("Skill 参数格式错误，请重新选择技能");
        }
    }

    /**
     * 构造最终发给 Agent 的用户提示词。
     *
     * @param chatMessageDTO 聊天请求
     * @param selection      技能选择结果
     * @param attachments 当前会话附件
     * @return 用户提示词
     */
    private String buildUserPrompt(ChatMessageDTO chatMessageDTO, SkillSelection selection,
            AttachmentSnapshot attachments) {
        String prompt = chatMessageDTO.getContent();
        if (selection.explicit() && !selection.skills().isEmpty()) {
            String names = selection.skills().stream()
                    .map(AiSkillsEntity::getName)
                    .collect(Collectors.joining(StrUtil.COMMA));
            prompt = StrUtil.format("{}, 使用 {} SKILL", prompt, names);
        }
        return prompt + attachmentWorkspaceService.renderPromptContext(attachments);
    }

    /**
     * Skill 选择结果。
     *
     * @param skills       当前回合可用的技能列表
     * @param explicit     是否为用户显式指定的技能（单个或多个）
     * @param errorMessage 错误消息
     */
    private record SkillSelection(List<AiSkillsEntity> skills, boolean explicit, String errorMessage) {

        /**
         * 构造一个成功的技能选择结果。
         *
         * @param skills   技能列表
         * @param explicit 是否为显式指定
         * @return 技能选择结果
         */
        private static SkillSelection of(List<AiSkillsEntity> skills, boolean explicit) {
            return new SkillSelection(skills, explicit, null);
        }

        /**
         * 构造一个失败的技能选择结果。
         *
         * @param errorMessage 错误消息
         * @return 技能选择结果
         */
        private static SkillSelection error(String errorMessage) {
            return new SkillSelection(List.of(), false, errorMessage);
        }

    }

}
