package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import cn.hutool.core.lang.Dict;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

public class BridgeFlowOutputSink implements FlowOutputSink {

    private final Sinks.Many<String> bridge = Sinks.many().unicast().onBackpressureBuffer();

    public Flux<String> asFlux() {
        return bridge.asFlux();
    }

    @Override
    public void attachContext(AiFlowContext ctx) {
        // 子流程桥接只关心内容片段。
    }

    @Override
    public void chunk(String text) {
        if (text != null) {
            bridge.tryEmitNext(text);
        }
    }

    @Override
    public void thinking(String text) {
        // 子流程思考内容不桥接为父流程内容。
    }

    @Override
    public void nodeDone(AiNodeDefinition node, Integer tokens, Long duration) {
        // 子流程节点完成事件不透传到父流程节点列表。
    }

    @Override
    public void error(String message) {
        bridge.tryEmitError(new RuntimeException(message));
    }

    @Override
    public void complete(Dict finalResult) {
        bridge.tryEmitComplete();
    }

}
