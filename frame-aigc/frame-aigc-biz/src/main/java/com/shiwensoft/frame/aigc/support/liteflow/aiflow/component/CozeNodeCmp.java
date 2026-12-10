package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.NodeCompletion;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiCozeNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.service.CozeWorkflowService;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

/**
 * Coze Bot 节点 LiteFlow 组件
 * <p>
 * 支持调用 Coze 平台的 Bot 对话能力
 * 支持流式响应和阻塞模式两种调用方式
 *
 * @author frame
 * @date 2025/12/24
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.COZE)
public class CozeNodeCmp extends AbstractAiFlowNodeComponent {

    private final CozeWorkflowService cozeWorkflowService;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) {
        AiCozeNode config = validateNodeConfig(node);
        Dict variables = getInputVariables(node, context);

        boolean isStreamTarget = context.getStreamingTargets().contains(node.getId());
        if (isStreamTarget) {
            long startTime = System.currentTimeMillis();
            Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
            Flux<String> flux = sink.asFlux();
            context.registerStreamSource(node.getId(), flux);
            StringBuilder builder = new StringBuilder();
            cozeWorkflowService.runStream(config, variables)
                    .subscribe(chunk -> {
                        builder.append(chunk);
                        sink.tryEmitNext(chunk);
                    }, err -> {
                        log.error("Coze 流式错误", err);
                        context.failStreamingNode(node.getId(), err);
                        context.getStreamCompletions().get(node.getId()).completeExceptionally(err);
                        sink.tryEmitError(err);
                    }, () -> {
                        long duration = System.currentTimeMillis() - startTime;
                        Dict output = Dict.create()
                                .set(FlowConstant.CONTENT, builder.toString())
                                .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
                        context.getStreamCompletions().get(node.getId())
                                .complete(new NodeCompletion(node, null, duration, output));
                        sink.tryEmitComplete();
                    });
            return Dict.create()
                    .set(FlowConstant.CONTENT, FlowConstant.STREAM_PLACEHOLDER)
                    .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
        }

        try {
            return cozeWorkflowService.runBlockingResult(config, variables);
        } catch (Exception e) {
            log.error("Coze Chat 阻塞调用失败", e);
            throw FlowException.nodeError(node.getId(), "[Coze节点] -> " + e.getMessage());
        }
    }

    /**
     * 验证 Coze 节点配置
     */
    private AiCozeNode validateNodeConfig(AiNodeDefinition node) {
        AiCozeNode config = node.getCozeParams();
        if (config == null) {
            throw FlowException.invalidParam("Coze节点配置无效");
        }

        if (StrUtil.isBlank(config.getBaseUrl())) {
            throw FlowException.invalidParam("Coze服务地址不能为空");
        }

        if (StrUtil.isBlank(config.getApiKey())) {
            throw FlowException.invalidParam("Coze API Key不能为空");
        }

        if (StrUtil.isBlank(config.getBotId())) {
            throw FlowException.invalidParam("Coze Bot ID不能为空");
        }

        return config;
    }

}
