package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.service.AiAssistantService;
import com.shiwensoft.frame.aigc.support.handler.core.FrameChatModelListener;
import com.shiwensoft.frame.aigc.support.systemone.DecisionRoutingService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.ExecutionStatusEnums;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiParamDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiQuestionNode;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import com.yomahub.liteflow.core.NodeSwitchComponent;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.json.JsonIntegerSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Triple;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.FLOW_QUESTION_JSON;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.FLOW_QUESTION_SYSTEM_JSON;

/**
 * 问答分类节点 LiteFlow 组件
 * <p>
 * 优先使用已配置的决策模型分类，未启用时使用节点 LLM，根据分类结果控制流程走向
 * 继承 NodeSwitchComponent 支持 SWITCH 表达式
 * 使用 AiService 自动管理会话记忆
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.QUESTION)
public class QuestionNodeCmp extends NodeSwitchComponent {

    private final ModelProvider modelProvider;

    private final DecisionRoutingService decisionRoutingService;

    /**
     * 执行问答分类选择
     * <p>
     * 返回下一个要执行的节点 ID
     *
     * @return 目标节点的 LiteFlow 组件 ID
     * @throws Exception 执行异常
     */
    @Override
    public String processSwitch() throws Exception {
        AiFlowContext ctx = this.getContextBean(AiFlowContext.class);
        AiNodeDefinition node = getCurrentNodeDefinition(ctx);
        long startTime = System.currentTimeMillis();

        log.debug("执行问答分类节点: {} (类型: {})", node.getId(), node.getType());

        try {
            // 标记节点为运行中
            node.setStatus(ExecutionStatusEnums.RUNNING.getValue());

            // 获取问答配置
            AiQuestionNode config = node.getQuestionParams();
            if (config == null) {
                throw FlowException.invalidParam("问答节点配置无效");
            }

            List<AiQuestionNode.Category> categories = config.getCategories();
            if (categories == null || categories.isEmpty()) {
                throw FlowException.invalidParam("问答节点分类选项无效");
            }

            // 获取输入参数
            Dict variables = getInputVariables(node, ctx);

            DecisionRoutingService.Selection<Integer> selection = decisionRoutingService.selectWorkflowIntent(
                    variables.getStr(AiQuestionNode.Fields.question),
                    categories.stream().map(AiQuestionNode.Category::toString).toList());
            String result;
            int caseIndex;
            if (selection.useLegacy()) {
                result = classifyWithChatModel(config, variables, ctx);
                caseIndex = findMatchingCategoryIndex(categories, result);
            } else if (selection.status() == DecisionRoutingService.Status.MATCH) {
                caseIndex = selection.items().get(0);
                result = categories.get(caseIndex).getName();
            } else {
                throw FlowException.invalidParam(selection.message("工作流意图分类"));
            }
            if (caseIndex < 0) {
                throw FlowException.invalidParam("问题分类结果未命中任何分类");
            }

            // 记录分支选择
            ctx.recordBranchSelection(node.getId(), caseIndex);

            // 更新节点状态
            long duration = System.currentTimeMillis() - startTime;
            Dict output = Dict.create()
                    .set(FlowConstant.INDEX, caseIndex)
                    .set(FlowConstant.RESULT, result)
                    .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
            updateNodeStatus(node, duration, output, ctx);

            // 返回分支 ID (与 EL 表达式中的 .id("branch_N") 对应)
            String branchId = "branch_" + caseIndex;
            log.debug("问答分类节点 {} 选择分支 {}, 分支ID: {}", node.getId(), caseIndex, branchId);
            return branchId;

        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            node.setStatus(ExecutionStatusEnums.ERROR.getValue());
            node.setDuration(duration);
            node.setError(e.getMessage());
            ctx.addExecutedNode(node);

            log.error("问答分类节点[{}]执行失败", node.getId(), e);
            throw FlowException.nodeError(node.getId(), "[问答分类节点] -> " + e.getMessage());
        }
    }

    /** 未启用决策或允许故障回退时，保留节点原有的聊天模型分类逻辑。 */
    String classifyWithChatModel(AiQuestionNode config, Dict variables, AiFlowContext ctx) {
        AiQuestionNode.Model modelConfig = config.getModelConfig();
        if (modelConfig == null) {
            throw FlowException.invalidParam("问答节点模型配置无效");
        }
        List<AiQuestionNode.Category> categories = config.getCategories();
        // 获取 AiAssistantService (自动管理会话记忆)
        Triple<ChatModel, AiAssistantService, String> modelTriple = modelProvider
                .getAiJSONAssistant(modelConfig.getModel());
        AiAssistantService assistantService = modelTriple.getMiddle();

        // 构建系统消息和用户消息
        String systemMessage = PromptBuilder.render(FLOW_QUESTION_SYSTEM_JSON);
        String userMessage = PromptBuilder.render(FLOW_QUESTION_JSON,
                Map.of("input", variables.getStr(AiQuestionNode.Fields.question),
                        "categories", categories.stream()
                                .map(AiQuestionNode.Category::toString)
                                .collect(Collectors.joining(StrUtil.LF)),
                        "jsonSchema", buildJsonSchema().toString()));

        // 调用模型 (AiService 自动管理会话记忆)
        String responseText = FrameChatModelListener.withFlowBilling(ctx.getAiFlowExecuteDTO(), () -> assistantService
                .chat(AiFlowNodeConstants.QUESTION + ctx.getConversationId(), systemMessage, userMessage));

        log.info("问答分类结果: {}", responseText);

        // 解析分类结果
        return JSONUtil.parseObj(responseText).getStr(FlowConstant.QUESTION_VALUE);

    }

    /**
     * 构建 JSON Schema（用于提示词）
     */
    private JsonSchema buildJsonSchema() {
        return JsonSchema.builder()
                .name("ClassificationResult")
                .rootElement(JsonObjectSchema.builder()
                        .addProperties(new LinkedHashMap<>() {{
                            put(FlowConstant.QUESTION_VALUE, JsonIntegerSchema.builder()
                                    .description("根据问题描述，最合适的分类结果值")
                                    .build());
                        }})
                        .required(FlowConstant.QUESTION_VALUE)
                        .additionalProperties(false)
                        .build())
                .build();
    }

    /**
     * 查找匹配的分类索引
     */
    private int findMatchingCategoryIndex(List<AiQuestionNode.Category> categories, String result) {
        if (categories == null || categories.isEmpty()) {
            return -1;
        }

        for (int i = 0; i < categories.size(); i++) {
            AiQuestionNode.Category category = categories.get(i);
            if (StrUtil.equalsIgnoreCase(result, category.getName())) {
                return i;
            }
        }

        return -1;
    }

    /**
     * 获取当前节点定义
     */
    private AiNodeDefinition getCurrentNodeDefinition(AiFlowContext ctx) {
        // 通过 tag 获取 DSL 节点ID
        String dslNodeId = this.getTag();
        // 如果 tag 为空，尝试从 nodeId 解析（兼容旧格式）
        if (dslNodeId == null || dslNodeId.isEmpty()) {
            dslNodeId = extractDslNodeId(this.getNodeId());
        }
        ctx.setCurrentNodeId(dslNodeId);
        return ctx.getNodeDefinition(dslNodeId);
    }

    /**
     * 从 LiteFlow nodeId 提取 DSL nodeId
     */
    private String extractDslNodeId(String liteflowNodeId) {
        if (liteflowNodeId == null) {
            return null;
        }
        if (liteflowNodeId.startsWith(AiFlowNodeConstants.PREFIX)) {
            String withoutPrefix = liteflowNodeId.substring(AiFlowNodeConstants.PREFIX.length());
            int underscoreIndex = withoutPrefix.indexOf('_');
            if (underscoreIndex > 0) {
                return withoutPrefix.substring(underscoreIndex + 1);
            }
        }
        return liteflowNodeId;
    }

    /**
     * 获取输入变量
     */
    private Dict getInputVariables(AiNodeDefinition node, AiFlowContext context) {
        Dict variables = Dict.create();
        List<AiParamDefinition> inputParams = node.getInputParams();
        if (inputParams == null || inputParams.isEmpty()) {
            return variables;
        }
        inputParams.forEach(param -> variables.set(param.getName(), context.getVariable(param.getType())));
        return variables;
    }

    /**
     * 更新节点状态
     */
    private void updateNodeStatus(AiNodeDefinition node, long duration, Dict output, AiFlowContext ctx) {
        node.setStatus(ExecutionStatusEnums.SUCCESS.getValue());
        node.setDuration(duration);
        node.setOutput(output);
        ctx.addExecutedNode(node);
        ctx.setVariables(node.getId(), output);
    }

}
