package com.shiwensoft.frame.aigc.support.liteflow.aiflow;

import cn.hutool.core.lang.Dict;
import com.shiwensoft.frame.aigc.dto.AiFlowExecuteDTO;
import com.shiwensoft.frame.aigc.entity.AiFlowEntity;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.component.EndNodeCmp;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.component.AbstractAiFlowNodeComponent;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.component.ParallelBranchLifecycleCmp;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.component.StartNodeCmp;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.component.SwitchBranchGuardCmp;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.component.SwitchNodeCmp;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.component.TextNodeCmp;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.component.VariableAggregatorNodeCmp;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.ExecutionStatusEnums;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.NodeTypeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowConnectionDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowDSLDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowExecuteResult;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiParamDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiEndNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiSwitchNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiTextNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiVariableAggregatorNode;
import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.enums.NodeTypeEnum;
import com.yomahub.liteflow.flow.FlowBus;
import com.yomahub.liteflow.property.LiteflowConfig;
import com.yomahub.liteflow.spi.spring.SpringAware;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiVariableAggregatorExecutionTests {

    private static final String TEST_FAIL = "aiflow_test_fail";

    private static final String TEST_SLOW = "aiflow_test_slow";

    private static volatile CountDownLatch slowStarted = new CountDownLatch(1);

    private static volatile CountDownLatch releaseSlow = new CountDownLatch(1);

    private static volatile CountDownLatch slowFinished = new CountDownLatch(1);

    private static FlowExecutor flowExecutor;

    private static GenericApplicationContext applicationContext;

    @BeforeAll
    static void initializeLiteFlow() {
        LiteflowConfig config = new LiteflowConfig();
        config.setPrintBanner(false);
        config.setWhenMaxWaitTime(5_000);
        config.setWhenMaxWaitTimeUnit(TimeUnit.MILLISECONDS);

        applicationContext = new GenericApplicationContext();
        applicationContext.registerBean(LiteflowConfig.class, () -> config);
        applicationContext.refresh();
        new SpringAware().setApplicationContext(applicationContext);

        FlowBus.cleanCache();
        flowExecutor = new FlowExecutor(config);

        FlowBus.addNode(AiFlowNodeConstants.START, "start", NodeTypeEnum.COMMON, StartNodeCmp.class);
        FlowBus.addNode(AiFlowNodeConstants.SWITCH, "switch", NodeTypeEnum.COMMON, SwitchNodeCmp.class);
        FlowBus.addNode(AiFlowNodeConstants.SWITCH_BRANCH_GUARD, "guard", NodeTypeEnum.BOOLEAN,
                SwitchBranchGuardCmp.class);
        FlowBus.addNode(AiFlowNodeConstants.PARALLEL_BRANCH_LIFECYCLE, "parallelBranchLifecycle",
                NodeTypeEnum.COMMON, ParallelBranchLifecycleCmp.class);
        FlowBus.addNode(AiFlowNodeConstants.TEXT, "text", NodeTypeEnum.COMMON, TextNodeCmp.class);
        FlowBus.addNode(AiFlowNodeConstants.VARIABLE_AGGREGATOR, "aggregator", NodeTypeEnum.COMMON,
                VariableAggregatorNodeCmp.class);
        FlowBus.addNode(AiFlowNodeConstants.END, "end", NodeTypeEnum.COMMON, EndNodeCmp.class);
        FlowBus.addNode(TEST_FAIL, "testFail", NodeTypeEnum.COMMON, FailingNodeCmp.class);
        FlowBus.addNode(TEST_SLOW, "testSlow", NodeTypeEnum.COMMON, SlowNodeCmp.class);
    }

    @AfterAll
    static void cleanLiteFlow() {
        FlowBus.cleanCache();
        applicationContext.close();
    }

    @Test
    void executesBothActiveBranchesThenAggregatorAndEndOnce() {
        AiFlowDSLDefinition dsl = createDsl();
        AiFlowEntity flow = new AiFlowEntity();
        flow.setId(1L);
        flow.setType("flow");
        AiFlowExecuteDTO request = new AiFlowExecuteDTO();
        request.setId(flow.getId());
        request.setConversationId("aggregator-execution-test");
        request.setParams(Dict.create());
        request.setEnvs(Dict.create());

        AiFlowExecuteResult result = new AiLiteFlowProcessor(flowExecutor, new AiFlowChainBuilder())
                .execute(flow, dsl, request);

        assertEquals(ExecutionStatusEnums.SUCCESS.getValue(), result.getExecuted());
        assertEquals(Map.of("left", List.of("branch-zero"), "right", List.of("branch-one")), result.getVariables().get("agg.result"));
        assertEquals(1, result.getNodes().stream().filter(node -> "agg".equals(node.getId())).count());
        assertEquals(1, result.getNodes().stream().filter(node -> "end".equals(node.getId())).count());
    }

    @Test
    void zeroActiveSwitchStillRunsAggregatorAndCommonEnd() {
        AiFlowDSLDefinition dsl = createDsl();
        dsl.getNodes().stream()
                .filter(node -> "switch".equals(node.getId()))
                .findFirst()
                .orElseThrow()
                .getSwitchParams()
                .setCode("function main(args) { return null; }");
        dsl.getNodes().stream()
                .filter(node -> "end".equals(node.getId()))
                .findFirst()
                .orElseThrow()
                .getEndParams()
                .setTemplate("done");

        AiFlowEntity flow = new AiFlowEntity();
        flow.setId(2L);
        flow.setType("flow");
        AiFlowExecuteDTO request = new AiFlowExecuteDTO();
        request.setId(flow.getId());
        request.setConversationId("aggregator-zero-branch-test");
        request.setParams(Dict.create());
        request.setEnvs(Dict.create());

        AiFlowExecuteResult result = new AiLiteFlowProcessor(flowExecutor, new AiFlowChainBuilder())
                .execute(flow, dsl, request);

        assertEquals(ExecutionStatusEnums.SUCCESS.getValue(), result.getExecuted());
        Map<?, ?> aggregated = (Map<?, ?>) result.getVariables().get("agg.result");
        assertTrue(aggregated.containsKey("left"));
        assertTrue(aggregated.containsKey("right"));
        assertEquals(List.of(), aggregated.get("left"));
        assertEquals(List.of(), aggregated.get("right"));
        assertEquals(1, result.getNodes().stream().filter(node -> "agg".equals(node.getId())).count());
        assertEquals(1, result.getNodes().stream().filter(node -> "end".equals(node.getId())).count());
    }

    @Test
    void failsFastAndInterruptsRunningSiblingBranch() throws InterruptedException {
        slowStarted = new CountDownLatch(1);
        releaseSlow = new CountDownLatch(1);
        slowFinished = new CountDownLatch(1);

        AiFlowDSLDefinition dsl = createFailFastDsl();
        AiFlowEntity flow = new AiFlowEntity();
        flow.setId(3L);
        flow.setType("flow");
        AiFlowExecuteDTO request = new AiFlowExecuteDTO();
        request.setId(flow.getId());
        request.setConversationId("aggregator-fail-fast-test");
        request.setParams(Dict.create());
        request.setEnvs(Dict.create());

        long startedAt = System.currentTimeMillis();
        AiFlowExecuteResult result;
        try {
            result = new AiLiteFlowProcessor(flowExecutor, new AiFlowChainBuilder()).execute(flow, dsl, request);
            assertEquals(ExecutionStatusEnums.ERROR.getValue(), result.getExecuted());
            assertTrue(result.getError().contains("branch failed"));
            assertTrue(System.currentTimeMillis() - startedAt < 3_000);
            assertEquals(0L, slowFinished.getCount());
        }
        finally {
            releaseSlow.countDown();
        }
        assertTrue(slowFinished.await(2, TimeUnit.SECONDS));
    }

    private static AiFlowDSLDefinition createDsl() {
        AiFlowDSLDefinition dsl = new AiFlowDSLDefinition();
        dsl.setNodes(List.of(node("start", NodeTypeConstants.START), switchNode(), textNode("text0", "branch-zero"),
                textNode("text1", "branch-one"), aggregatorNode(), endNode()));
        dsl.setConnections(List.of(connection("start", "switch", null), connection("switch", "text0", 0),
                connection("switch", "text1", 1), connection("text0", "agg", null),
                connection("text1", "agg", null), connection("agg", "end", null)));
        return dsl;
    }

    private static AiFlowDSLDefinition createFailFastDsl() {
        AiFlowDSLDefinition dsl = new AiFlowDSLDefinition();
        AiNodeDefinition fail = node("fail", "test_fail");
        fail.setOutputParams(List.of(param("result", "String")));
        AiNodeDefinition slow = node("slow", "test_slow");
        slow.setOutputParams(List.of(param("result", "String")));
        AiNodeDefinition aggregator = aggregatorNode();
        aggregator.getVariableAggregatorParams().setMappings(List.of(
                mapping("left", 0, "fail.result"), mapping("right", 1, "slow.result")));
        dsl.setNodes(List.of(node("start", NodeTypeConstants.START), switchNode(), fail, slow, aggregator, endNode()));
        dsl.setConnections(List.of(connection("start", "switch", null), connection("switch", "fail", 0),
                connection("switch", "slow", 1), connection("fail", "agg", null),
                connection("slow", "agg", null), connection("agg", "end", null)));
        return dsl;
    }

    private static AiNodeDefinition switchNode() {
        AiNodeDefinition node = node("switch", NodeTypeConstants.SWITCH);
        AiSwitchNode params = new AiSwitchNode();
        params.setCode("function main(args) { return [0, 1]; }");
        params.setCases(List.of(switchCase("0"), switchCase("1")));
        node.setSwitchParams(params);
        return node;
    }

    private static AiSwitchNode.Case switchCase(String value) {
        AiSwitchNode.Case item = new AiSwitchNode.Case();
        item.setName(value);
        item.setValue(value);
        return item;
    }

    private static AiNodeDefinition textNode(String id, String content) {
        AiNodeDefinition node = node(id, NodeTypeConstants.TEXT);
        AiTextNode params = new AiTextNode();
        params.setContent(content);
        node.setTextParams(params);
        node.setOutputParams(List.of(param("result", "String")));
        return node;
    }

    private static AiNodeDefinition aggregatorNode() {
        AiNodeDefinition node = node("agg", NodeTypeConstants.VARIABLE_AGGREGATOR);
        AiVariableAggregatorNode params = new AiVariableAggregatorNode();
        params.setSourceNodeId("switch");
        params.setMappings(List.of(mapping("left", 0, "text0.result"), mapping("right", 1, "text1.result")));
        node.setVariableAggregatorParams(params);
        node.setOutputParams(List.of(param("result", "Object")));
        return node;
    }

    private static AiVariableAggregatorNode.Mapping mapping(String name, int branchIndex, String source) {
        AiVariableAggregatorNode.Mapping mapping = new AiVariableAggregatorNode.Mapping();
        mapping.setName(name);
        mapping.setBranchIndex(branchIndex);
        mapping.setSource(source);
        return mapping;
    }

    private static AiNodeDefinition endNode() {
        AiNodeDefinition node = node("end", NodeTypeConstants.END);
        AiEndNode params = new AiEndNode();
        params.setTemplate("${combined.left}|${combined.right}");
        node.setEndParams(params);
        node.setInputParams(List.of(param("combined", "agg.result")));
        return node;
    }

    private static AiNodeDefinition node(String id, String type) {
        AiNodeDefinition node = new AiNodeDefinition();
        node.setId(id);
        node.setType(type);
        return node;
    }

    private static AiParamDefinition param(String name, String type) {
        AiParamDefinition param = new AiParamDefinition();
        param.setName(name);
        param.setType(type);
        return param;
    }

    private static AiFlowConnectionDefinition connection(String sourceId, String targetId, Integer portIndex) {
        AiFlowConnectionDefinition connection = new AiFlowConnectionDefinition();
        connection.setSourceId(sourceId);
        connection.setTargetId(targetId);
        connection.setPortIndex(portIndex);
        return connection;
    }

    public static class FailingNodeCmp extends AbstractAiFlowNodeComponent {

        @Override
        protected Dict doProcess(AiNodeDefinition node,
                                 com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext context)
                throws Exception {
            if (!slowStarted.await(2, TimeUnit.SECONDS)) {
                throw new IllegalStateException("slow branch did not start");
            }
            throw new IllegalStateException("branch failed");
        }

    }

    public static class SlowNodeCmp extends AbstractAiFlowNodeComponent {

        @Override
        protected Dict doProcess(AiNodeDefinition node,
                                 com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext context)
                throws Exception {
            slowStarted.countDown();
            try {
                releaseSlow.await(10, TimeUnit.SECONDS);
                return Dict.create().set("result", "slow");
            }
            finally {
                slowFinished.countDown();
            }
        }

    }

}
