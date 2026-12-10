package com.shiwensoft.frame.aigc.support.rule;

import cn.hutool.core.lang.Pair;
import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiPromptTemplateEntity;
import com.shiwensoft.frame.aigc.service.AiNoMemoryStreamAssistantService;
import com.shiwensoft.frame.aigc.service.AiPromptTemplateService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import dev.langchain4j.model.chat.StreamingChatModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.Map;

/**
 * 信息图生成规则
 * <p>
 * 将用户的文本描述转换为 AntV Infographic 语法，用于生成精美的信息图
 *
 * @author frame
 * @date 2026-01-12
 */
@Slf4j
@Component("infographicChatRule")
@RequiredArgsConstructor
public class InfographicChatRule implements ChatRule {

    private final AiPromptTemplateService aiPromptTemplateService;
    private final ModelProvider modelProvider;

    /**
     * 处理信息图生成请求
     *
     * @param chatMessageDTO 聊天消息DTO
     * @return 流式返回生成的 Infographic 语法
     */
    @Override
    public Flux<AiMessageResultDTO> process(ChatMessageDTO chatMessageDTO) {
        try {
            // 1. 获取 gen-infographic.st 模板
            AiPromptTemplateEntity template = aiPromptTemplateService.getByCode(
                    PromptCodeConstants.GEN_INFOGRAPHIC
            );

            if (template == null) {
                log.error("信息图生成模板未找到: {}", PromptCodeConstants.GEN_INFOGRAPHIC);
                AiMessageResultDTO errorResult = new AiMessageResultDTO("模板未找到，请联系管理员配置 gen-infographic.st 模板");
                errorResult.setInfographicStatus("error");
                return Flux.just(errorResult);
            }

            // 2. 获取模型
            String modelName = chatMessageDTO.getModelName();
            Pair<StreamingChatModel, AiNoMemoryStreamAssistantService> streamAssistantPair = modelProvider.getAiNoMemoryStreamAssistant(modelName);

            // 3. 调用 LLM 流式生成
            String request = PromptBuilder.renderContent(template.getContent(), template.getTemplateType(),
                    Map.of("input", chatMessageDTO.getContent()));
            return streamAssistantPair.getValue().chat("将用户描述转换为可直接渲染的 AntV Infographic 源码。", request)
                    .map(chunk -> {
                        // 创建流式响应
                        AiMessageResultDTO result = new AiMessageResultDTO();
                        result.setMessage(chunk);
                        result.setInfographicSyntax(chunk);
                        return result;
                    })
                    .doOnError(e -> log.error("信息图生成失败", e))
                    .onErrorResume(e -> {
                        String errorMsg = "生成失败: " + e.getMessage();
                        return Flux.just(new AiMessageResultDTO(errorMsg));
                    });

        } catch (Exception e) {
            log.error("信息图生成异常", e);
            AiMessageResultDTO errorResult = new AiMessageResultDTO("生成异常: " + e.getMessage());
            errorResult.setInfographicStatus("error");
            return Flux.just(errorResult);
        }
    }
}
