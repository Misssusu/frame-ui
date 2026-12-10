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
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiMCPNode;
import com.shiwensoft.frame.aigc.support.rule.McpChatRule;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * MCP (Model Context Protocol) 节点 LiteFlow 组件
 * <p>
 * 支持与外部工具和服务的标准化交互
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.MCP)
public class McpNodeCmp extends AbstractAiFlowNodeComponent {

    private final McpChatRule mcpChatRule;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) {
        return processMcp(node, context);
    }

    /**
     * 处理 MCP 调用
     */
    private Dict processMcp(AiNodeDefinition node, AiFlowContext context) {
        // 验证节点配置
        AiMCPNode config = validateNodeConfig(node);

        // 获取输入参数并处理消息模板
        Dict variables = getInputVariables(node, context);
        String inputMessage = FreeMarkerKit.render(config.getPrompt(), variables);

        // 构建 ChatMessageDTO
        ChatMessageDTO chatMessageDTO = buildChatMessageDTO(config, inputMessage, context);

        // 调用 McpChatRule 处理 MCP 调用
        return processMcpCallViaRule(chatMessageDTO, context, node);
    }

    /**
     * 验证 MCP 节点配置
     */
    private AiMCPNode validateNodeConfig(AiNodeDefinition node) {
        AiMCPNode config = node.getMcpParams();
        if (config == null) {
            throw FlowException.invalidParam("MCP节点配置无效");
        }

        if (StrUtil.isBlank(config.getPrompt())) {
            throw FlowException.invalidParam("MCP节点输入消息不能为空");
        }

        return config;
    }

    /**
     * 构建 ChatMessageDTO 对象
     */
    private ChatMessageDTO buildChatMessageDTO(AiMCPNode config, String inputMessage, AiFlowContext context) {
        ChatMessageDTO chatMessageDTO = new ChatMessageDTO();
        chatMessageDTO.setContent(inputMessage);
        // 设置会话ID，拼接节点类型避免会话混乱
        chatMessageDTO.setConversationId(AiFlowNodeConstants.MCP + context.getConversationId());

        // 设置扩展详情（MCP配置）
        if (StrUtil.isNotBlank(config.getMcpId())) {
            ChatMessageDTO.ExtDetails extDetails = new ChatMessageDTO.ExtDetails();
            extDetails.setMcpId(config.getMcpId());
            chatMessageDTO.setExtDetails(extDetails);
        }

        return chatMessageDTO;
    }

    /**
     * 通过 McpChatRule 处理 MCP 调用
     */
    private Dict processMcpCallViaRule(ChatMessageDTO chatMessageDTO, AiFlowContext context, AiNodeDefinition node) {
        AtomicReference<String> resultContent = new AtomicReference<>("");
        AtomicInteger totalTokens = new AtomicInteger(0);

        try {
            // 调用 McpChatRule 处理
            Flux<AiMessageResultDTO> resultFlux = mcpChatRule.process(chatMessageDTO);

            resultFlux.doOnNext(result -> {
                String content = result.getMessage();
                if (StrUtil.isNotBlank(content)) {
                    resultContent.updateAndGet(current -> current + content);
                }
            }).doOnComplete(() -> {
                node.setOutput(Dict.create().set(FlowConstant.CONTENT, resultContent.get()));
            }).doOnError(error -> {
                // 处理错误情况
                log.error("MCP调用过程中发生错误", error);
            }).onErrorComplete().blockLast();
        } catch (Exception e) {
            log.error("MCP调用执行失败", e);
            throw FlowException.nodeError(context.getFlowId().toString(), "[MCP节点] -> " + e.getMessage());
        }

        // 格式化并返回结果
        return Dict.create()
                .set(FlowConstant.CONTENT, resultContent.get())
                .set(FlowConstant.ROLE, "assistant")
                .set(FlowConstant.TOKENS, totalTokens.get())
                .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
    }

}
