package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiDataNode;
import com.shiwensoft.frame.aigc.support.rule.DatabaseChatRule;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * AI 问数节点 LiteFlow 组件。
 *
 * @author frame
 * @date 2026/07/08
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.AI_DATA)
public class AiDataNodeCmp extends AbstractAiFlowNodeComponent {

    private final DatabaseChatRule databaseChatRule;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) {
        AiDataNode config = validateNodeConfig(node);
        Dict variables = getInputVariables(node, context);
        String prompt = FreeMarkerKit.render(config.getPrompt(), variables);

        log.info("AI问数节点[{}]开始执行: dataId={}, model={}", node.getId(), config.getDataId(), config.getModel());

        ChatMessageDTO chatMessageDTO = buildChatMessageDTO(config, prompt, context);
        String markdownTable = databaseChatRule.processTableOnly(chatMessageDTO);

        return Dict.create()
                .set(FlowConstant.CONTENT, markdownTable)
                .set(FlowConstant.RESULT, markdownTable)
                .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
    }

    /**
     * 验证 AI 问数节点配置。
     */
    private AiDataNode validateNodeConfig(AiNodeDefinition node) {
        AiDataNode config = node.getAiDataParams();
        if (config == null) {
            throw FlowException.invalidParam("AI问数节点配置无效");
        }
        if (config.getDataId() == null) {
            throw FlowException.invalidParam("请选择问数数据集");
        }
        if (StrUtil.isBlank(config.getModel())) {
            throw FlowException.invalidParam("请选择大模型");
        }
        if (StrUtil.isBlank(config.getPrompt())) {
            throw FlowException.invalidParam("AI问数节点问题不能为空");
        }
        return config;
    }

    private ChatMessageDTO buildChatMessageDTO(AiDataNode config, String prompt, AiFlowContext context) {
        ChatMessageDTO chatMessageDTO = new ChatMessageDTO();
        chatMessageDTO.setContent(prompt);
        chatMessageDTO.setModelName(config.getModel());
        chatMessageDTO.setConversationId(buildConversationId(context));
        chatMessageDTO.setMessageKey(System.currentTimeMillis());
        chatMessageDTO.setInner(true);

        ChatMessageDTO.ExtDetails extDetails = new ChatMessageDTO.ExtDetails();
        extDetails.setDataId(config.getDataId());
        extDetails.setTableOnly(true);
        chatMessageDTO.setExtDetails(extDetails);
        return chatMessageDTO;
    }

    private String buildConversationId(AiFlowContext context) {
        String conversationId = StrUtil.blankToDefault(context.getConversationId(), String.valueOf(context.getFlowId()));
        return AiFlowNodeConstants.AI_DATA + "_" + conversationId;
    }

}
