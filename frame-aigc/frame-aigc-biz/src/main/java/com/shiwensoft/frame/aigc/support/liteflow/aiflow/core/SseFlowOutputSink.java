package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import cn.hutool.core.lang.Dict;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowEvent;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

public class SseFlowOutputSink implements FlowOutputSink {

    // 并行分支共享一个 sink；所有发送（包括终止信号）串行化，避免 FAIL_NON_SERIALIZED 丢事件。
    private final Sinks.Many<AiFlowEvent> sink = Sinks.many().unicast().onBackpressureBuffer();

    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    private final Long flowId;

    private AiFlowContext ctx;

    public SseFlowOutputSink(Long flowId) {
        this.flowId = flowId;
    }

    public Flux<AiFlowEvent> asFlux() {
        return sink.asFlux().doOnCancel(() -> cancelled.set(true));
    }

    @Override
    public void attachContext(AiFlowContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public synchronized void chunk(String text) {
        if (cancelled.get() || text == null) {
            return;
        }
        AiFlowEvent event = newEvent(AiFlowEvent.Type.CONTENT);
        event.setContent(text);
        sink.tryEmitNext(event);
    }

    @Override
    public synchronized void thinking(String text) {
        if (cancelled.get() || text == null) {
            return;
        }
        AiFlowEvent event = newEvent(AiFlowEvent.Type.THINKING);
        event.setContent(text);
        event.setThinking(true);
        sink.tryEmitNext(event);
    }

    @Override
    public synchronized void nodeDone(AiNodeDefinition node, Integer tokens, Long duration) {
        if (cancelled.get()) {
            return;
        }
        AiFlowEvent event = newEvent(AiFlowEvent.Type.NODE_DONE);
        event.setNodeId(node.getId());
        event.setNodeType(node.getType());
        event.setTokens(tokens);
        event.setDuration(duration);
        if (ctx != null) {
            event.setNodes(new ArrayList<>(ctx.getExecutedNodes()));
        }
        sink.tryEmitNext(event);
    }

    @Override
    public synchronized void error(String message) {
        error(message, null);
    }

    @Override
    public synchronized void error(String message, String nodeId) {
        if (cancelled.get()) {
            return;
        }
        AiFlowEvent event = newEvent(AiFlowEvent.Type.ERROR);
        event.setError(message);
        event.setNodeId(nodeId);
        sink.tryEmitNext(event);
        sink.tryEmitComplete();
    }

    @Override
    public synchronized void complete(Dict finalResult) {
        if (cancelled.get()) {
            return;
        }
        AiFlowEvent event = newEvent(AiFlowEvent.Type.FLOW_DONE);
        event.setResult(finalResult);
        if (ctx != null) {
            event.setNodes(new ArrayList<>(ctx.getExecutedNodes()));
            event.setTokens(ctx.getTotalTokens());
            event.setDuration(System.currentTimeMillis() - ctx.getStartTime());
        }
        sink.tryEmitNext(event);
        sink.tryEmitComplete();
    }

    private AiFlowEvent newEvent(AiFlowEvent.Type type) {
        AiFlowEvent event = new AiFlowEvent();
        event.setType(type);
        event.setFlowId(flowId);
        event.setTimestamp(System.currentTimeMillis());
        return event;
    }

}
