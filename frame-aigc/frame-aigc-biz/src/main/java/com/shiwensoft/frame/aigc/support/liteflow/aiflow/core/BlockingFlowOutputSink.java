package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import cn.hutool.core.lang.Dict;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.ExecutionStatusEnums;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowExecuteResult;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Blocking 模式输出收集器。
 */
public class BlockingFlowOutputSink implements FlowOutputSink {

    private final StringBuilder content = new StringBuilder();

    private Dict finalResult;

    private String errorMessage;

    private AiFlowContext ctx;

    @Override
    public void attachContext(AiFlowContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public void chunk(String text) {
        if (text != null) {
            content.append(text);
        }
    }

    @Override
    public void thinking(String text) {
        // Blocking 响应不输出思考内容。
    }

    @Override
    public void nodeDone(AiNodeDefinition node, Integer tokens, Long duration) {
        // 节点快照由上下文维护。
    }

    @Override
    public void error(String message) {
        this.errorMessage = message;
    }

    @Override
    public void complete(Dict finalResult) {
        this.finalResult = finalResult;
    }

    public AiFlowExecuteResult collect() {
        Map<String, Object> resultMap = new LinkedHashMap<>();
        if (finalResult != null) {
            resultMap.putAll(finalResult);
        }
        resultMap.put("content", content.toString());

        AiFlowExecuteResult result = new AiFlowExecuteResult();
        if (ctx != null) {
            result.setNodes(new ArrayList<>(ctx.getExecutedNodes()));
            result.setVariables(ctx.getVariables());
            result.setTotalTokens(ctx.getTotalTokens());
            result.setDuration(System.currentTimeMillis() - ctx.getStartTime());
        }
        result.setResult(resultMap);
        if (errorMessage != null) {
            result.setExecuted(ExecutionStatusEnums.ERROR.getValue());
            result.setError(errorMessage);
        }
        else {
            result.setExecuted(ExecutionStatusEnums.SUCCESS.getValue());
        }
        return result;
    }

}
