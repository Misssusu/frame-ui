package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiSkillsNode;
import com.shiwensoft.frame.aigc.support.rule.AgentSkillsChatRule;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Skills 节点 LiteFlow 组件
 * <p>
 * 通过 Claude Agent SDK 调用 AI Skills 能力，支持流式输出
 *
 * @author frame
 * @date 2026/03/27
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.SKILLS)
public class SkillsNodeCmp extends AbstractAiFlowNodeComponent {

    private final AgentSkillsChatRule agentSkillsChatRule;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) {
        return processSkills(node, context);
    }

    private Dict processSkills(AiNodeDefinition node, AiFlowContext context) {
        AiSkillsNode config = validateNodeConfig(node);

        // 获取输入参数并渲染提示词模板
        Dict variables = getInputVariables(node, context);
        String inputMessage = FreeMarkerKit.render(config.getPrompt(), variables);

        // 构建 ChatMessageDTO
        ChatMessageDTO chatMessageDTO = buildChatMessageDTO(config, inputMessage, context);

        // 调用 SkillsChatRule 处理
        return processSkillsCallViaRule(chatMessageDTO, context, node);
    }

    private AiSkillsNode validateNodeConfig(AiNodeDefinition node) {
        AiSkillsNode config = node.getSkillsParams();
        if (config == null) {
            throw FlowException.invalidParam("Skills节点配置无效");
        }
        if (StrUtil.isBlank(config.getPrompt())) {
            throw FlowException.invalidParam("Skills节点输入消息不能为空");
        }
        return config;
    }

    private ChatMessageDTO buildChatMessageDTO(AiSkillsNode config, String inputMessage, AiFlowContext context) {
        ChatMessageDTO chatMessageDTO = new ChatMessageDTO();
        chatMessageDTO.setContent(inputMessage);
        chatMessageDTO.setConversationId(AiFlowNodeConstants.SKILLS + context.getConversationId());

        ChatMessageDTO.ExtDetails extDetails = new ChatMessageDTO.ExtDetails();
        extDetails.setSkillId(config.getSkillId());
        chatMessageDTO.setExtDetails(extDetails);

        return chatMessageDTO;
    }

    private Dict processSkillsCallViaRule(ChatMessageDTO chatMessageDTO, AiFlowContext context, AiNodeDefinition node) {
        AtomicReference<String> resultContent = new AtomicReference<>(StrUtil.EMPTY);

        try {
            Flux<AiMessageResultDTO> resultFlux = agentSkillsChatRule.process(chatMessageDTO);

            resultFlux.doOnNext(result -> {
                String content = result.getMessage();
                if (StrUtil.isNotBlank(content)) {
                    resultContent.updateAndGet(current -> current + content);
                }
            }).doOnComplete(() -> {
                node.setOutput(Dict.create().set(FlowConstant.CONTENT, resultContent.get()));
            }).doOnError(error -> {
                log.error("Skills调用过程中发生错误", error);
            }).onErrorComplete().blockLast();
        } catch (Exception e) {
            log.error("Skills调用执行失败", e);
            throw FlowException.nodeError(node.getId(), "[Skills节点] -> " + e.getMessage());
        }

        return Dict.create()
                .set(FlowConstant.CONTENT, resultContent.get())
                .set(FlowConstant.ROLE, "assistant")
                .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
    }

}
