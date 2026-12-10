package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONException;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.service.AiAssistantService;
import com.shiwensoft.frame.aigc.support.handler.core.FrameChatModelListener;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiStructuredNode;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.shiwensoft.frame.aigc.support.util.JSONRepairUtil;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageType;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.FLOW_FORMAT_JSON;

/**
 * 结构化输出节点 LiteFlow 组件
 * <p>
 * 用于在工作流中调用大语言模型生成符合指定 JSON Schema 的结构化数据
 * 支持字段类型定义、自动验证和 JSON 修复
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.STRUCTURED)
public class StructuredNodeCmp extends AbstractAiFlowNodeComponent {

    private final ModelProvider modelProvider;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) throws Exception {
        try {
            // 1. 验证节点配置
            AiStructuredNode config = validateNodeConfig(node);

            // 2. 生成 JSON Schema
            String jsonSchema = generateJsonSchema(config.getJsonFields());

            // 3. 获取输入参数并处理消息模板
            Dict variables = getInputVariables(node, context);
            List<ChatMessage> chatMessages = processChatMessages(config.getMessages(), variables);

            // 4. 调用模型获取结构化输出
            return processStructuredOutput(chatMessages, config.getModelConfig(), context, node, jsonSchema);

        } catch (FlowException e) {
            throw e;
        } catch (Exception e) {
            log.error("结构化输出节点[{}]执行失败", node.getId(), e);
            throw FlowException.nodeError(node.getId(), "[结构化输出节点] -> " + e.getMessage());
        }
    }

    /**
     * 验证结构化输出节点配置的有效性
     */
    private AiStructuredNode validateNodeConfig(AiNodeDefinition node) {
        AiStructuredNode config = node.getStructuredParams();
        if (config == null) {
            throw FlowException.invalidParam("结构化输出节点配置无效");
        }

        AiStructuredNode.Model modelConfig = config.getModelConfig();
        if (modelConfig == null) {
            throw FlowException.invalidParam("结构化输出节点模型配置无效");
        }

        List<AiStructuredNode.Message> messages = config.getMessages();
        if (messages == null || messages.isEmpty()) {
            throw FlowException.invalidParam("结构化输出节点消息配置无效");
        }

        List<AiStructuredNode.JsonField> jsonFields = config.getJsonFields();
        if (jsonFields == null || jsonFields.isEmpty()) {
            throw FlowException.invalidParam("结构化输出节点JSON字段配置无效");
        }

        return config;
    }

    /**
     * 根据字段定义生成 JSON Schema
     */
    private String generateJsonSchema(List<AiStructuredNode.JsonField> fields) {
        JSONObject schema = new JSONObject();
        schema.set("type", "object");

        JSONObject properties = new JSONObject();
        List<String> required = new ArrayList<>();

        for (AiStructuredNode.JsonField field : fields) {
            if (StrUtil.isBlank(field.getName())) {
                continue;
            }

            JSONObject fieldSchema = new JSONObject();

            // 转换类型（前端类型 -> JSON Schema 类型）
            String type = convertType(field.getType());
            fieldSchema.set("type", type);

            // 添加描述（如果有）
            if (StrUtil.isNotBlank(field.getDescription())) {
                fieldSchema.set("description", field.getDescription());
            }

            properties.set(field.getName(), fieldSchema);
            required.add(field.getName());
        }

        schema.set("properties", properties);
        schema.set("required", required);
        return schema.toString();
    }

    /**
     * 类型转换（前端类型 -> JSON Schema 类型）
     */
    private String convertType(String frontendType) {
        if (StrUtil.isBlank(frontendType)) {
            return "string";
        }

        return switch (frontendType.toLowerCase()) {
            case "number" -> "number";
            case "boolean" -> "boolean";
            case "object" -> "object";
            case "array" -> "array";
            default -> "string";
        };
    }

    /**
     * 处理聊天消息，替换变量
     */
    private List<ChatMessage> processChatMessages(List<AiStructuredNode.Message> messages, Dict variables) {
        return messages.stream().map(msg -> {
            // 使用模板引擎渲染消息内容
            String renderedContent = FreeMarkerKit.render(msg.getContent(), variables);

            // 根据消息角色创建对应类型的 ChatMessage
            if (msg.getRole().equalsIgnoreCase(ChatMessageType.AI.name())) {
                return AiMessage.aiMessage(renderedContent);
            }
            return UserMessage.from(renderedContent);
        }).collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * 处理结构化输出请求
     */
    private Dict processStructuredOutput(List<ChatMessage> chatMessages, AiStructuredNode.Model modelConfig,
                                         AiFlowContext context, AiNodeDefinition node, String jsonSchema) {
        // 获取非流式 AI 助手
        Pair<ChatModel, AiAssistantService> assistantPair = YesNoEnum.YES.getCode().equals(modelConfig.getIsVision())
                ? modelProvider.getAiVisionAssistant(modelConfig.getModel())
                : modelProvider.getAiAssistant(modelConfig.getModel());

        // 提取用户消息
        String userMessage = chatMessages.stream()
                .filter(chatMessage -> chatMessage.type().equals(ChatMessageType.USER))
                .findFirst()
                .map(chatMessage -> {
                    UserMessage message = (UserMessage) chatMessage;
                    return message.singleText();
                })
                .orElse(StrUtil.EMPTY);

        // 构建系统消息（包含 JSON Schema）
        String systemMsg = PromptBuilder.render(FLOW_FORMAT_JSON) + jsonSchema;

        // 调用模型
        Result<String> result = FrameChatModelListener.withFlowBilling(context.getAiFlowExecuteDTO(),
                () -> assistantPair.getValue()
                    .chatResult(AiFlowNodeConstants.STRUCTURED + context.getConversationId(), systemMsg, userMessage));

        log.info("结构化输出节点[{}]模型响应: {}", node.getId(), result.content());

        // JSON 验证和解析
        return validateAndParseJson(context, result, node);
    }

    /**
     * 验证并解析 JSON 字符串
     */
    private Dict validateAndParseJson(AiFlowContext context, Result<String> result, AiNodeDefinition node) {
        // 使用 JSONRepairUtil 修复 JSON 字符串
        String repairedContent = JSONRepairUtil.repair(result.content());

        String content = result.content();
        try {
            log.debug("[结构化输出节点] JSON修复完成，原始内容: {}, 修复后: {}", content, repairedContent);

            // 尝试解析 JSON
            JSONObject jsonObject = JSONUtil.parseObj(repairedContent);

            log.info("[结构化输出节点] JSON解析成功: {}", jsonObject);

            // 返回结果
            return Dict.create()
                    .set(FlowConstant.RESULT, jsonObject)
                    .set(FlowConstant.CONTENT, jsonObject.toStringPretty())
                    .set(FlowConstant.TOKENS, result.tokenUsage() != null ? result.tokenUsage().totalTokenCount() : 0)
                    .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());

        } catch (JSONException e) {
            log.error("[结构化输出节点] JSON解析失败，清理后内容: {}", content, e);
            throw FlowException.nodeError(node.getId(), "JSON解析失败: " + e.getMessage() + ", 内容: " + content);
        } catch (Exception e) {
            log.error("[结构化输出节点] JSON修复失败，原始内容: {}", content, e);
            throw FlowException.nodeError(node.getId(), "JSON修复失败: " + e.getMessage() + ", 内容: " + content);
        }
    }

}
