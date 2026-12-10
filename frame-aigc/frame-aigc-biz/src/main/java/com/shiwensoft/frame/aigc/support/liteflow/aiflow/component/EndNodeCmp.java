package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.ExecutionStatusEnums;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowOutputSink;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiParamDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.VariablePathResolver;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.NodeCompletion;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.TemplateToken;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Collectors;

/**
 * 结束节点 LiteFlow 组件。
 */
@Slf4j
@LiteflowComponent(AiFlowNodeConstants.END)
public class EndNodeCmp extends AbstractAiFlowNodeComponent {

    /**
     * 可流式直出的节点输出字段，与 FlowCompiler 保持一致
     */
    private static final Set<String> STREAMABLE_FIELDS = Set.of(FlowConstant.CONTENT, FlowConstant.RESULT);

    @Override
    public void process() throws Exception {
        AiFlowContext ctx = getAiFlowContext();
        AiNodeDefinition node = getCurrentNodeDefinition();
        long startTime = System.currentTimeMillis();

        try {
            node.setStatus(ExecutionStatusEnums.RUNNING.getValue());
            FlowOutputSink sink = ctx.getOutputSink();
            if (sink == null) {
                throw new IllegalStateException("FlowOutputSink 未注入");
            }

            List<TemplateToken> tokens = node.getEndParams().getParsedTokens();
            Map<String, AiParamDefinition> outputParamMap = collectOutputParamMap(node);
            HashSet<String> emittedStreamingNodes = new HashSet<>();
            for (TemplateToken token : tokens) {
                if (token.isText()) {
                    sink.chunk(token.text());
                    continue;
                }
                AiParamDefinition outputParam = outputParamMap.get(token.variableName());
                if (outputParam == null) {
                    throw FlowException.nodeError(node.getId(), "End 模板引用的输出变量不存在: ${" + token.variableName() + "}");
                }
                SourceRef source = parseSourceRef(outputParam.getType());
                // ${变量.属性} 与非 content/result 字段不参与流式直出，按完成值读取
                boolean streamable = source != null && !token.hasPropertyPath()
                        && STREAMABLE_FIELDS.contains(source.field())
                        && ctx.getStreamingTargets().contains(source.nodeId());
                if (streamable && emittedStreamingNodes.add(source.nodeId())) {
                    emitStreamingRef(ctx, sink, source.nodeId(), source.field(), token.variableName());
                }
                else {
                    Object value = readVariable(ctx, outputParam.getType());
                    if (token.hasPropertyPath()) {
                        value = VariablePathResolver.readPath(value, token.propertyPath());
                    }
                    sink.chunk(toDisplayText(value));
                }
            }

            Dict finalResult = collectFinalResult(node, ctx);
            long duration = System.currentTimeMillis() - startTime;
            node.setStatus(ExecutionStatusEnums.SUCCESS.getValue());
            node.setDuration(duration);
            node.setOutput(finalResult);
            ctx.addExecutedNode(node);
            sink.nodeDone(node, null, duration);
            sink.complete(finalResult);
            ctx.setVariable(FlowConstant.RESULT, finalResult);
        }
        catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            updateNodeStatusError(node, duration, e.getMessage());
            FlowOutputSink sink = ctx.getOutputSink();
            if (sink != null) {
                sink.error(e.getMessage());
            }
            log.error("End 节点执行失败: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) {
        return Dict.create();
    }

    /**
     * 对象 / 数组输出为 Markdown JSON 代码块，便于对话区阅读；标量原样输出。
     */
    static String toDisplayText(Object value) {
        if (Objects.isNull(value)) {
            return StrUtil.EMPTY;
        }
        if (value instanceof Map || value instanceof Collection || ArrayUtil.isArray(value)) {
            return "\n```json\n" + FreeMarkerKit.toJson(value, true) + "\n```\n";
        }
        return String.valueOf(value);
    }

    private Map<String, AiParamDefinition> collectOutputParamMap(AiNodeDefinition node) {
        if (node.getInputParams() == null) {
            return Map.of();
        }
        return node.getInputParams()
                .stream()
                .filter(param -> param.getName() != null)
                .collect(Collectors.toMap(AiParamDefinition::getName, Function.identity(), (left, right) -> left));
    }

    private SourceRef parseSourceRef(String value) {
        if (value == null || !value.contains(".")) {
            return null;
        }
        int dotIndex = value.indexOf('.');
        return new SourceRef(value.substring(0, dotIndex), value.substring(dotIndex + 1));
    }

    private void emitStreamingRef(AiFlowContext ctx, FlowOutputSink sink, String nodeId, String field, String variableName) {
        Flux<String> source = ctx.getStreamSources().get(nodeId);
        CompletableFuture<NodeCompletion> completion = ctx.getStreamCompletions().get(nodeId);
        if (source == null || completion == null) {
            throw FlowException.nodeError(nodeId, "End 模板变量未产生流式输出: ${" + variableName + "} -> " + nodeId + "." + field);
        }
        try {
            source.doOnNext(sink::chunk).blockLast();
            NodeCompletion comp = completion.join();
            ctx.completeStreamingNode(nodeId, comp);
        }
        catch (CompletionException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw FlowException.nodeError(nodeId, "End 模板读取流式节点失败: " + cause.getMessage());
        }
    }

    private Object readVariable(AiFlowContext ctx, String source) {
        if (source == null) {
            return null;
        }
        SourceRef sourceRef = parseSourceRef(source);
        if (sourceRef != null) {
            Object value = readVariable(ctx, sourceRef.nodeId(), sourceRef.field());
            if (value != null) {
                return value;
            }
            // nodeId.field 未命中时走上下文多级点路径解析，支持 nodeId.result.a 直接映射
        }
        return ctx.getVariable(source);
    }

    private Object readVariable(AiFlowContext ctx, String nodeId, String field) {
        Object scoped = ctx.getVariable(nodeId, field);
        if (scoped != null) {
            return scoped;
        }
        Object nodeValue = ctx.getVariables().get(nodeId);
        if (nodeValue instanceof Dict dict) {
            return dict.get(field);
        }
        return null;
    }

    private Dict collectFinalResult(AiNodeDefinition node, AiFlowContext ctx) {
        Dict result = Dict.create();
        if (node.getInputParams() == null) {
            return result;
        }
        for (AiParamDefinition param : node.getInputParams()) {
            result.set(param.getName(), ctx.getVariable(param.getType()));
        }
        return result;
    }

    private record SourceRef(String nodeId, String field) {
    }

}
