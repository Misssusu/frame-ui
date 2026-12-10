package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.NodeCompletion;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiDifyNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.service.DifyWorkflowService;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

/**
 * Dify Workflow 节点 LiteFlow 组件
 * <p>
 * 支持调用外部 Dify 平台的 Workflow 能力
 * 支持流式响应和阻塞模式两种调用方式
 *
 * @author frame
 * @date 2025/12/22
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.DIFY)
public class DifyNodeCmp extends AbstractAiFlowNodeComponent {

    private final DifyWorkflowService difyWorkflowService;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) {
        AiDifyNode config = validateNodeConfig(node);
        Dict variables = getInputVariables(node, context);

        boolean isStreamTarget = context.getStreamingTargets().contains(node.getId());
        if (isStreamTarget) {
            long startTime = System.currentTimeMillis();
            Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
            Flux<String> flux = sink.asFlux();
            context.registerStreamSource(node.getId(), flux);
            StringBuilder builder = new StringBuilder();
            difyWorkflowService.runStream(config, variables)
                    .subscribe(chunk -> {
                        builder.append(chunk);
                        sink.tryEmitNext(chunk);
                    }, err -> {
                        log.error("Dify 流式错误", err);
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
            return difyWorkflowService.runBlockingResult(config, variables);
        } catch (Exception e) {
            log.error("Dify Workflow 阻塞调用失败", e);
            throw FlowException.nodeError(node.getId(), "[Dify节点] -> " + e.getMessage());
        }
    }

    /**
     * 验证 Dify 节点配置
     */
    private AiDifyNode validateNodeConfig(AiNodeDefinition node) {
        AiDifyNode config = node.getDifyParams();
        if (config == null) {
            throw FlowException.invalidParam("Dify节点配置无效");
        }

        if (StrUtil.isBlank(config.getBaseUrl())) {
            throw FlowException.invalidParam("Dify服务地址不能为空");
        }

        if (StrUtil.isBlank(config.getApiKey())) {
            throw FlowException.invalidParam("Dify API Key不能为空");
        }

        return config;
    }

}
