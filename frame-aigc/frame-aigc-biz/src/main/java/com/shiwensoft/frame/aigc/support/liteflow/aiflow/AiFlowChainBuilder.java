package com.shiwensoft.frame.aigc.support.liteflow.aiflow;

import cn.hutool.core.util.IdUtil;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowConnectionDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowDSLDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiParamDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiLoopNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiQuestionNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiSwitchNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiVariableAggregatorNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.yomahub.liteflow.builder.el.LiteFlowChainELBuilder;
import com.yomahub.liteflow.flow.FlowBus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;
import java.util.regex.Pattern;

import static com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.NodeTypeConstants.*;

/**
 * AI Flow LiteFlow Chain 构建器
 * <p>
 * 负责将 JSON DSL 转换为 LiteFlow EL 表达式并动态注册 Chain
 * <p>
 * 转换规则:
 * - 顺序节点: THEN(a, b, c)
 * - SWITCH/QUESTION 分支: SWITCH(switchNode).TO(branch0, branch1, ...)
 * - LOOP 循环: FOR(loopNode).DO(THEN(child))
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@Component
public class AiFlowChainBuilder {

    /**
     * Chain 名称前缀
     */
    private static final String CHAIN_PREFIX = "aiflow_chain_";

    /**
     * 循环体只允许业务执行节点，控制流节点不能作为循环体。
     */
    private static final Set<String> LOOP_UNSUPPORTED_CHILD_NODE_TYPES = Set.of(START, END, LOOP, SWITCH, QUESTION,
            VARIABLE_AGGREGATOR.toLowerCase(Locale.ROOT));

    /**
     * 聚合字段名称约束。
     */
    private static final Pattern AGGREGATOR_FIELD_PATTERN = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    /**
     * 构建并注册 LiteFlow Chain
     *
     * @param flowId 流程ID
     * @param dsl    DSL 定义
     * @return Chain 名称
     */
    public String buildChain(Long flowId, AiFlowDSLDefinition dsl) {
        // 生成唯一的 Chain 名称（避免同流程同毫秒或不同画布草稿并发冲突）
        String chainName = CHAIN_PREFIX + flowId + "_" + IdUtil.fastSimpleUUID();

        // 构建 EL 表达式
        String elExpression = buildELExpression(dsl);

        log.info("构建 LiteFlow Chain: name={}, el={}", chainName, elExpression);

        // 动态注册 Chain
        LiteFlowChainELBuilder.createChain()
                .setChainName(chainName)
                .setEL(elExpression)
                .build();

        return chainName;
    }

    /**
     * 销毁 Chain（用于清理）
     *
     * @param chainName Chain 名称
     */
    public void destroyChain(String chainName) {
        try {
            FlowBus.removeChain(chainName);
            log.debug("Chain {} 执行完成", chainName);
        } catch (Exception e) {
            log.warn("销毁 Chain {} 失败: {}", chainName, e.getMessage());
        }
    }

    /**
     * 构建 EL 表达式
     */
    String buildELExpression(AiFlowDSLDefinition dsl) {
        List<AiNodeDefinition> nodes = dsl.getNodes();
        List<AiFlowConnectionDefinition> connections = dsl.getConnections();

        // 构建节点映射
        Map<String, AiNodeDefinition> nodeMap = nodes.stream()
                .collect(Collectors.toMap(AiNodeDefinition::getId, n -> n));

        // 构建连接映射: sourceId -> List<Connection> (按 portIndex 排序)
        Map<String, List<AiFlowConnectionDefinition>> connectionMap = connections.stream()
                .collect(Collectors.groupingBy(AiFlowConnectionDefinition::getSourceId,
                        Collectors.collectingAndThen(Collectors.toList(),
                                list -> list.stream()
                                        .sorted(Comparator.comparingInt(c -> c.getPortIndex() != null ? c.getPortIndex() : 0))
                                        .collect(Collectors.toList()))));

        Map<String, AiNodeDefinition> aggregatorBySourceId = collectAggregatorBySourceId(nodes);

        validateDslGraph(nodes, nodeMap, connectionMap, aggregatorBySourceId);

        // 查找 START 节点
        AiNodeDefinition startNode = nodes.stream()
                .filter(n -> START.equalsIgnoreCase(n.getType()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("未找到 START 节点"));

        // 从 START 节点递归构建 EL 表达式
        Set<String> visited = new HashSet<>();
        StringBuilder el = new StringBuilder();
        el.append("THEN(");
        buildNodeEL(startNode, nodeMap, connectionMap, aggregatorBySourceId, el, visited, null);
        el.append(")");

        return el.toString();
    }

    /**
     * 递归构建节点 EL 表达式
     */
    private void buildNodeEL(AiNodeDefinition node, Map<String, AiNodeDefinition> nodeMap,
                             Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                             Map<String, AiNodeDefinition> aggregatorBySourceId, StringBuilder el, Set<String> visited,
                             String stopNodeId) {

        if (node == null || Objects.equals(node.getId(), stopNodeId) || visited.contains(node.getId())) {
            return;
        }

        String nodeId = node.getId();
        String nodeType = node.getType().toLowerCase();

        visited.add(nodeId);

        // 获取后续连接
        List<AiFlowConnectionDefinition> outgoingConnections = connectionMap.getOrDefault(nodeId,
                Collections.emptyList());

        // 根据节点类型处理
        switch (nodeType) {
            case SWITCH:
                el.append(buildLiteFlowNodeId(node));
                buildParallelSwitchEL(node, outgoingConnections, nodeMap, connectionMap, aggregatorBySourceId, el,
                        visited, resolveBranchStopNodeId(nodeId, aggregatorBySourceId, stopNodeId));
                buildAggregatorAfterSource(nodeId, nodeMap, connectionMap, aggregatorBySourceId, el, visited, stopNodeId);
                break;

            case QUESTION:
                buildQuestionSwitchEL(node, outgoingConnections, nodeMap, connectionMap, aggregatorBySourceId, el,
                        visited, resolveBranchStopNodeId(nodeId, aggregatorBySourceId, stopNodeId));
                buildAggregatorAfterSource(nodeId, nodeMap, connectionMap, aggregatorBySourceId, el, visited, stopNodeId);
                break;

            case LOOP:
                // 循环节点: FOR(node).DO(THEN(child))
                String loopNodeId = buildLiteFlowNodeId(node);
                el.append("FOR(").append(loopNodeId).append(")");
                buildLoopEL(node, nodeMap, connectionMap, aggregatorBySourceId, el, visited);
                // 继续处理循环后的节点
                buildNextNodesAfterLoop(node, outgoingConnections, nodeMap, connectionMap, aggregatorBySourceId, el,
                        visited, stopNodeId);
                break;

            case END:
                // END 节点
                el.append(buildLiteFlowNodeId(node));
                break;

            default:
                // 普通节点: 先添加节点，再处理后续节点
                el.append(buildLiteFlowNodeId(node));
                buildSequentialNodes(outgoingConnections, nodeMap, connectionMap, aggregatorBySourceId, el, visited,
                        stopNodeId);
                break;
        }
    }

    /**
     * 构建分支节点 EL 表达式
     * <p>
     * 格式: SWITCH(node).TO(THEN(...).id("branch_0"), THEN(...).id("branch_1"), ...)
     * <p>
     * 每个分支使用 .id("branch_N") 标识，processSwitch() 返回对应的分支 ID
     */
    private void buildParallelSwitchEL(AiNodeDefinition switchNode, List<AiFlowConnectionDefinition> connections,
                                       Map<String, AiNodeDefinition> nodeMap,
                                       Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                                       Map<String, AiNodeDefinition> aggregatorBySourceId, StringBuilder el,
                                       Set<String> visited, String stopNodeId) {

        if (connections.isEmpty()) {
            return;
        }

        List<String> branches = new ArrayList<>();
        Map<Integer, List<AiFlowConnectionDefinition>> branchConnections = connections.stream()
                .collect(Collectors.groupingBy(c -> c.getPortIndex() != null ? c.getPortIndex() : 0));
        List<Integer> sortedPortIndexes = branchConnections.keySet().stream().sorted().toList();
        int branchCount = getBranchCount(switchNode);

        for (Integer portIndex : sortedPortIndexes) {
            AiFlowConnectionDefinition connection = branchConnections.get(portIndex).get(0);
            AiNodeDefinition targetNode = nodeMap.get(connection.getTargetId());
            if (targetNode == null) {
                continue;
            }

            StringBuilder branchEl = new StringBuilder();
            Set<String> branchVisited = new HashSet<>(visited);
            boolean interruptible = !containsNestedParallelSwitch(targetNode.getId(), stopNodeId, nodeMap,
                    connectionMap, aggregatorBySourceId, new HashSet<>());
            branchEl.append("CATCH(THEN(")
                    .append(buildParallelBranchLifecycleId("start", switchNode.getId(), portIndex, branchCount,
                            interruptible))
                    .append(", IF(")
                    .append(buildSwitchGuardId(switchNode.getId(), portIndex))
                    .append(", THEN(");
            int branchBodyStart = branchEl.length();
            buildNodeEL(targetNode, nodeMap, connectionMap, aggregatorBySourceId, branchEl, branchVisited, stopNodeId);
            if (branchEl.length() == branchBodyStart) {
                branchEl.append(buildBranchArrivalId(switchNode.getId(), portIndex));
            }
            branchEl.append(")), ")
                    .append(buildParallelBranchLifecycleId("await", switchNode.getId(), portIndex, branchCount,
                            interruptible))
                    .append(")).DO(")
                    .append(buildParallelBranchLifecycleId("fail", switchNode.getId(), portIndex, branchCount,
                            interruptible))
                    .append(")");
            branches.add(branchEl.toString());
        }

        if (!branches.isEmpty()) {
            el.append(", WHEN(");
            el.append(String.join(", ", branches));
            el.append(")");
        }
    }

    /**
     * 构建问答节点排他分支表达式。
     */
    private void buildQuestionSwitchEL(AiNodeDefinition switchNode, List<AiFlowConnectionDefinition> connections,
                                       Map<String, AiNodeDefinition> nodeMap,
                                       Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                                       Map<String, AiNodeDefinition> aggregatorBySourceId, StringBuilder el,
                                       Set<String> visited, String stopNodeId) {

        if (connections.isEmpty()) {
            // 没有分支连接，只添加节点本身
            el.append(buildLiteFlowNodeId(switchNode));
            return;
        }

        // 收集分支
        List<String> branches = new ArrayList<>();

        // 按 portIndex 分组处理每个分支
        Map<Integer, List<AiFlowConnectionDefinition>> branchConnections = connections.stream()
                .collect(Collectors.groupingBy(c -> c.getPortIndex() != null ? c.getPortIndex() : 0));

        // 按索引排序处理分支
        List<Integer> sortedPortIndexes = branchConnections.keySet().stream().sorted().collect(Collectors.toList());

        for (Integer portIndex : sortedPortIndexes) {
            List<AiFlowConnectionDefinition> branchConns = branchConnections.get(portIndex);
            if (branchConns.isEmpty()) {
                continue;
            }

            // 获取分支目标节点
            String targetNodeId = branchConns.get(0).getTargetId();
            AiNodeDefinition targetNode = nodeMap.get(targetNodeId);

            if (targetNode != null) {
                // 构建分支子表达式，使用 .id("branch_N") 标识
                StringBuilder branchEl = new StringBuilder();
                Set<String> branchVisited = new HashSet<>(visited);
                branchEl.append("THEN(");
                int branchBodyStart = branchEl.length();
                buildNodeEL(targetNode, nodeMap, connectionMap, aggregatorBySourceId, branchEl, branchVisited, stopNodeId);
                if (branchEl.length() == branchBodyStart) {
                    branchEl.append(buildBranchArrivalId(switchNode.getId(), portIndex));
                }
                branchEl.append(").id(\"branch_").append(portIndex).append("\")");
                branches.add(branchEl.toString());
            }
        }

        // 生成 SWITCH(node).TO(...) 表达式
        String switchNodeId = buildLiteFlowNodeId(switchNode);
        el.append("SWITCH(").append(switchNodeId).append(")");
        if (!branches.isEmpty()) {
            el.append(".TO(");
            el.append(String.join(", ", branches));
            el.append(")");
        }
    }

    /**
     * 构建循环节点 EL 表达式
     * <p>
     * 格式: FOR(node).DO(THEN(child))
     */
    private void buildLoopEL(AiNodeDefinition loopNode, Map<String, AiNodeDefinition> nodeMap,
                             Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                             Map<String, AiNodeDefinition> aggregatorBySourceId, StringBuilder el, Set<String> visited) {

        AiLoopNode loopConfig = loopNode.getLoopParams();
        if (loopConfig == null) {
            return;
        }

        // 获取循环子节点
        List<AiNodeDefinition> childNodes = loopConfig.getChildNodes();
        // 将 Map 转换为 AiFlowConnectionDefinition
        List<AiFlowConnectionDefinition> childConnections = convertToConnectionDefinitions(
                loopConfig.getChildConnections());

        if (childNodes == null || childNodes.isEmpty()) {
            return;
        }

        // 构建子节点映射
        Map<String, AiNodeDefinition> childNodeMap = childNodes.stream()
                .collect(Collectors.toMap(AiNodeDefinition::getId, n -> n));

        // 构建子连接映射
        Map<String, List<AiFlowConnectionDefinition>> childConnectionMap = childConnections != null
                ? childConnections.stream()
                .collect(Collectors.groupingBy(AiFlowConnectionDefinition::getSourceId,
                        Collectors.collectingAndThen(Collectors.toList(), list -> list.stream()
                                .sorted(Comparator.comparingInt(c -> c.getPortIndex() != null ? c.getPortIndex() : 0))
                                .collect(Collectors.toList()))))
                : Collections.emptyMap();

        AiNodeDefinition firstChildNode = childNodes.get(0);

        // 构建循环体 EL
        StringBuilder doEl = new StringBuilder();
        Set<String> loopVisited = new HashSet<>();
        doEl.append("THEN(");
        buildNodeEL(firstChildNode, childNodeMap, childConnectionMap, aggregatorBySourceId, doEl, loopVisited, null);
        doEl.append(")");

        // 生成 FOR.DO 表达式
        el.append(".DO(");
        el.append(doEl);
        el.append(")");
    }

    /**
     * 处理循环后的后续节点
     */
    private void buildNextNodesAfterLoop(AiNodeDefinition loopNode, List<AiFlowConnectionDefinition> connections,
                                         Map<String, AiNodeDefinition> nodeMap,
                                         Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                                         Map<String, AiNodeDefinition> aggregatorBySourceId, StringBuilder el,
                                         Set<String> visited, String stopNodeId) {

        // 循环节点的连接可能指向循环后的节点
        for (AiFlowConnectionDefinition conn : connections) {
            String targetNodeId = conn.getTargetId();
            AiNodeDefinition targetNode = nodeMap.get(targetNodeId);

            if (targetNode != null && !Objects.equals(targetNodeId, stopNodeId) && !visited.contains(targetNodeId)) {
                el.append(", ");
                buildNodeEL(targetNode, nodeMap, connectionMap, aggregatorBySourceId, el, visited, stopNodeId);
            }
        }
    }

    /**
     * 构建顺序节点列表
     */
    private void buildSequentialNodes(List<AiFlowConnectionDefinition> connections,
                                      Map<String, AiNodeDefinition> nodeMap,
                                      Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                                      Map<String, AiNodeDefinition> aggregatorBySourceId, StringBuilder el,
                                      Set<String> visited, String stopNodeId) {

        for (AiFlowConnectionDefinition conn : connections) {
            String targetNodeId = conn.getTargetId();
            AiNodeDefinition targetNode = nodeMap.get(targetNodeId);

            if (targetNode != null && !Objects.equals(targetNodeId, stopNodeId) && !visited.contains(targetNodeId)) {
                el.append(", ");
                buildNodeEL(targetNode, nodeMap, connectionMap, aggregatorBySourceId, el, visited, stopNodeId);
            }
        }
    }

    /**
     * 获取分支递归构建的停止节点。
     */
    private String resolveBranchStopNodeId(String sourceNodeId,
                                           Map<String, AiNodeDefinition> aggregatorBySourceId,
                                           String outerStopNodeId) {
        AiNodeDefinition aggregator = aggregatorBySourceId.get(sourceNodeId);
        return aggregator != null ? aggregator.getId() : outerStopNodeId;
    }

    /**
     * 在来源节点的全部分支完成后，只编译一次聚合节点及其公共后缀。
     */
    private void buildAggregatorAfterSource(String sourceNodeId, Map<String, AiNodeDefinition> nodeMap,
                                            Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                                            Map<String, AiNodeDefinition> aggregatorBySourceId, StringBuilder el,
                                            Set<String> visited, String outerStopNodeId) {
        AiNodeDefinition aggregator = aggregatorBySourceId.get(sourceNodeId);
        if (aggregator == null || Objects.equals(aggregator.getId(), outerStopNodeId) || visited.contains(aggregator.getId())) {
            return;
        }

        visited.add(aggregator.getId());
        el.append(", ").append(buildLiteFlowNodeId(aggregator));
        List<AiFlowConnectionDefinition> outgoingConnections = connectionMap.getOrDefault(aggregator.getId(),
                Collections.emptyList());
        buildSequentialNodes(outgoingConnections, nodeMap, connectionMap, aggregatorBySourceId, el, visited,
                outerStopNodeId);
    }

    /**
     * 构建 LiteFlow 节点ID
     * <p>
     * 格式: aiflow_{nodeType}.tag("{nodeId}")
     * <p>
     * 使用 tag 来区分同一类型节点的不同实例，
     * 组件中通过 this.getTag() 获取 DSL 节点ID
     */
    private String buildLiteFlowNodeId(AiNodeDefinition node) {
        String nodeType = node.getType().toLowerCase();
        String componentId = AiFlowNodeConstants.PREFIX + nodeType;
        String dslNodeId = node.getId();

        // 使用 tag 语法: componentId.tag("dslNodeId")
        return componentId + ".tag(\"" + dslNodeId + "\")";
    }

    /**
     * 构建 Switch 分支守卫组件 ID。
     *
     * @param switchNodeId Switch 节点ID
     * @param portIndex    分支索引
     * @return 守卫组件表达式
     */
    private String buildSwitchGuardId(String switchNodeId, Integer portIndex) {
        return AiFlowNodeConstants.SWITCH_BRANCH_GUARD + ".tag(\"" + switchNodeId + ":" + portIndex + "\")";
    }

    /**
     * 构建空分支到达组件 ID。
     */
    private String buildBranchArrivalId(String sourceNodeId, Integer portIndex) {
        return AiFlowNodeConstants.BRANCH_ARRIVAL + ".tag(\"" + sourceNodeId + ":" + portIndex + "\")";
    }

    /**
     * 构建 Switch 并行分支生命周期组件 ID。
     */
    private String buildParallelBranchLifecycleId(String action, String sourceNodeId, Integer portIndex,
                                                  int branchCount, boolean interruptible) {
        return AiFlowNodeConstants.PARALLEL_BRANCH_LIFECYCLE + ".tag(\"" + action + ":" + sourceNodeId + ":"
                + portIndex + ":" + branchCount + ":" + interruptible + "\")";
    }

    /**
     * 判断当前分支是否包含会创建子线程的内层 Switch。包含时不直接中断父线程，由内层协调器先安全收口。
     */
    private boolean containsNestedParallelSwitch(String nodeId, String stopNodeId,
                                                 Map<String, AiNodeDefinition> nodeMap,
                                                 Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                                                 Map<String, AiNodeDefinition> aggregatorBySourceId,
                                                 Set<String> visited) {
        if (nodeId == null || Objects.equals(nodeId, stopNodeId) || !visited.add(nodeId)) {
            return false;
        }
        AiNodeDefinition node = nodeMap.get(nodeId);
        if (node == null) {
            return false;
        }
        if (SWITCH.equalsIgnoreCase(node.getType()) && aggregatorBySourceId.containsKey(nodeId)) {
            return true;
        }
        return connectionMap.getOrDefault(nodeId, Collections.emptyList()).stream()
                .anyMatch(connection -> containsNestedParallelSwitch(connection.getTargetId(), stopNodeId, nodeMap,
                        connectionMap, aggregatorBySourceId, visited));
    }

    /**
     * 根据流程ID生成 Chain 名称（用于查询）
     *
     * @param flowId 流程ID
     * @return Chain 名称模式
     */
    public static String getChainNamePattern(Long flowId) {
        return CHAIN_PREFIX + flowId + "_*";
    }

    /**
     * 将 Map 列表转换为 AiFlowConnectionDefinition 列表
     * <p>
     * 用于处理 AiLoopNode 中的 childConnections 字段
     *
     * @param mapList Map 列表
     * @return AiFlowConnectionDefinition 列表
     */
    private List<AiFlowConnectionDefinition> convertToConnectionDefinitions(List<Map<String, Object>> mapList) {
        if (mapList == null || mapList.isEmpty()) {
            return Collections.emptyList();
        }

        return mapList.stream().map(map -> {
            AiFlowConnectionDefinition conn = new AiFlowConnectionDefinition();
            conn.setSourceId((String) map.get("sourceId"));
            conn.setTargetId((String) map.get("targetId"));
            Object portIndex = map.get("portIndex");
            if (portIndex instanceof Number) {
                conn.setPortIndex(((Number) portIndex).intValue());
            }
            return conn;
        }).collect(Collectors.toList());
    }

    /**
     * 按来源节点收集显式变量聚合节点。
     */
    private Map<String, AiNodeDefinition> collectAggregatorBySourceId(List<AiNodeDefinition> nodes) {
        Map<String, AiNodeDefinition> result = new HashMap<>();
        for (AiNodeDefinition node : nodes) {
            if (!VARIABLE_AGGREGATOR.equalsIgnoreCase(node.getType())) {
                continue;
            }
            AiVariableAggregatorNode config = node.getVariableAggregatorParams();
            if (config == null || config.getSourceNodeId() == null || config.getSourceNodeId().isBlank()) {
                throw FlowException.invalidFlow("变量聚合节点[" + node.getId() + "]未绑定来源节点");
            }
            AiNodeDefinition duplicate = result.putIfAbsent(config.getSourceNodeId(), node);
            if (duplicate != null) {
                throw FlowException.invalidFlow("来源节点[" + config.getSourceNodeId() + "]只能绑定一个变量聚合节点");
            }
        }
        return result;
    }

    /**
     * 校验显式变量聚合节点及其封闭分支区域。
     */
    private void validateVariableAggregatorNode(AiNodeDefinition aggregator,
                                                Map<String, AiNodeDefinition> nodeMap,
                                                Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                                                Map<String, AiNodeDefinition> aggregatorBySourceId) {
        AiVariableAggregatorNode config = aggregator.getVariableAggregatorParams();
        AiNodeDefinition sourceNode = nodeMap.get(config.getSourceNodeId());
        if (sourceNode == null || (!SWITCH.equalsIgnoreCase(sourceNode.getType())
                && !QUESTION.equalsIgnoreCase(sourceNode.getType()))) {
            throw FlowException.invalidFlow("变量聚合节点[" + aggregator.getId() + "]的来源必须是分支节点或问题分类节点");
        }

        int branchCount = getBranchCount(sourceNode);
        if (branchCount <= 0) {
            throw FlowException.invalidFlow("来源节点[" + sourceNode.getId() + "]未配置分支");
        }

        Map<Integer, List<AiFlowConnectionDefinition>> branchConnections = connectionMap
                .getOrDefault(sourceNode.getId(), Collections.emptyList())
                .stream()
                .collect(Collectors.groupingBy(conn -> conn.getPortIndex() != null ? conn.getPortIndex() : 0));
        for (Integer portIndex : branchConnections.keySet()) {
            if (portIndex < 0 || portIndex >= branchCount) {
                throw FlowException.invalidFlow("来源节点[" + sourceNode.getId() + "]存在超出分支范围的端口连接: " + portIndex);
            }
        }

        List<Set<String>> branchRegions = new ArrayList<>();
        List<Set<String>> mappingRegions = new ArrayList<>();
        for (int branchIndex = 0; branchIndex < branchCount; branchIndex++) {
            List<AiFlowConnectionDefinition> outgoing = branchConnections.getOrDefault(branchIndex, Collections.emptyList());
            if (outgoing.size() != 1) {
                throw FlowException.invalidFlow("来源节点[" + sourceNode.getId() + "]的分支[" + branchIndex
                        + "]必须且只能有一个下游连接");
            }
            Set<String> region = new LinkedHashSet<>();
            collectBranchRegion(outgoing.get(0).getTargetId(), aggregator.getId(), sourceNode.getId(), nodeMap,
                    connectionMap, aggregatorBySourceId, new HashSet<>(), new HashSet<>(), region);
            branchRegions.add(region);

            Set<String> mappingRegion = new LinkedHashSet<>();
            collectMappingVisibleRegion(outgoing.get(0).getTargetId(), aggregator.getId(), nodeMap, connectionMap,
                    aggregatorBySourceId, new HashSet<>(), mappingRegion);
            mappingRegions.add(mappingRegion);
        }

        validateFirstSharedNode(aggregator.getId(), sourceNode.getId(), branchRegions);
        validateAggregatorIncoming(aggregator.getId(), sourceNode.getId(), branchRegions, connectionMap);
        validateAggregatorMappings(aggregator, mappingRegions, nodeMap, branchCount);

        List<AiFlowConnectionDefinition> aggregatorOutgoing = connectionMap.getOrDefault(aggregator.getId(),
                Collections.emptyList());
        if (aggregatorOutgoing.size() != 1) {
            throw FlowException.invalidFlow("变量聚合节点[" + aggregator.getId() + "]必须且只能有一个下游连接");
        }
        Set<String> endNodeIds = new LinkedHashSet<>();
        collectTerminalEndNodeIds(aggregator.getId(), nodeMap, connectionMap, new HashSet<>(), new HashSet<>(),
                endNodeIds);
        if (endNodeIds.size() != 1) {
            throw FlowException.invalidFlow("变量聚合节点[" + aggregator.getId() + "]后必须且只能到达一个结束节点");
        }
    }

    private int getBranchCount(AiNodeDefinition sourceNode) {
        if (SWITCH.equalsIgnoreCase(sourceNode.getType())) {
            AiSwitchNode config = sourceNode.getSwitchParams();
            return config != null && config.getCases() != null ? config.getCases().size() : 0;
        }
        AiQuestionNode config = sourceNode.getQuestionParams();
        return config != null && config.getCategories() != null ? config.getCategories().size() : 0;
    }

    private void collectBranchRegion(String nodeId, String aggregatorId, String sourceNodeId,
                                     Map<String, AiNodeDefinition> nodeMap,
                                     Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                                     Map<String, AiNodeDefinition> aggregatorBySourceId, Set<String> visiting,
                                     Set<String> completed, Set<String> region) {
        if (Objects.equals(nodeId, aggregatorId)) {
            region.add(aggregatorId);
            return;
        }
        if (completed.contains(nodeId)) {
            return;
        }
        if (!visiting.add(nodeId)) {
            throw FlowException.invalidFlow("来源节点[" + sourceNodeId + "]的汇聚分支存在循环依赖");
        }

        AiNodeDefinition node = nodeMap.get(nodeId);
        if (node == null) {
            throw FlowException.invalidFlow("来源节点[" + sourceNodeId + "]的分支目标节点不存在: " + nodeId);
        }
        if (END.equalsIgnoreCase(node.getType())) {
            throw FlowException.invalidFlow("来源节点[" + sourceNodeId + "]的分支不能在变量聚合前结束");
        }
        if ((SWITCH.equalsIgnoreCase(node.getType()) || QUESTION.equalsIgnoreCase(node.getType()))
                && !aggregatorBySourceId.containsKey(node.getId())) {
            throw FlowException.invalidFlow("嵌套来源节点[" + node.getId() + "]必须先绑定自己的变量聚合节点");
        }

        region.add(nodeId);
        List<AiFlowConnectionDefinition> outgoing = connectionMap.getOrDefault(nodeId, Collections.emptyList());
        if (outgoing.isEmpty()) {
            throw FlowException.invalidFlow("来源节点[" + sourceNodeId + "]存在未到达变量聚合节点的分支路径: " + nodeId);
        }
        for (AiFlowConnectionDefinition connection : outgoing) {
            collectBranchRegion(connection.getTargetId(), aggregatorId, sourceNodeId, nodeMap, connectionMap,
                    aggregatorBySourceId, visiting, completed, region);
        }
        visiting.remove(nodeId);
        completed.add(nodeId);
    }

    /**
     * 收集映射可见区域。已闭合的内层分支只暴露其来源节点、聚合结果和公共后缀，不暴露内部支路变量。
     */
    private void collectMappingVisibleRegion(String nodeId, String aggregatorId,
                                             Map<String, AiNodeDefinition> nodeMap,
                                             Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                                             Map<String, AiNodeDefinition> aggregatorBySourceId, Set<String> visited,
                                             Set<String> region) {
        if (nodeId == null || !visited.add(nodeId)) {
            return;
        }
        region.add(nodeId);
        if (Objects.equals(nodeId, aggregatorId)) {
            return;
        }

        AiNodeDefinition node = nodeMap.get(nodeId);
        AiNodeDefinition nestedAggregator = node != null
                && (SWITCH.equalsIgnoreCase(node.getType()) || QUESTION.equalsIgnoreCase(node.getType()))
                ? aggregatorBySourceId.get(nodeId) : null;
        if (nestedAggregator != null && !Objects.equals(nestedAggregator.getId(), aggregatorId)) {
            collectMappingVisibleRegion(nestedAggregator.getId(), aggregatorId, nodeMap, connectionMap,
                    aggregatorBySourceId, visited, region);
            return;
        }

        for (AiFlowConnectionDefinition connection : connectionMap.getOrDefault(nodeId, Collections.emptyList())) {
            collectMappingVisibleRegion(connection.getTargetId(), aggregatorId, nodeMap, connectionMap,
                    aggregatorBySourceId, visited, region);
        }
    }

    private void validateFirstSharedNode(String aggregatorId, String sourceNodeId, List<Set<String>> branchRegions) {
        for (int left = 0; left < branchRegions.size(); left++) {
            for (int right = left + 1; right < branchRegions.size(); right++) {
                Set<String> intersections = new LinkedHashSet<>(branchRegions.get(left));
                intersections.retainAll(branchRegions.get(right));
                intersections.remove(aggregatorId);
                if (!intersections.isEmpty()) {
                    throw FlowException.invalidFlow("变量聚合节点[" + aggregatorId + "]必须是来源节点[" + sourceNodeId
                            + "]各分支首次共享的下游节点，提前汇合节点: " + intersections.iterator().next());
                }
            }
        }
    }

    private void validateAggregatorIncoming(String aggregatorId, String sourceNodeId, List<Set<String>> branchRegions,
                                            Map<String, List<AiFlowConnectionDefinition>> connectionMap) {
        Set<String> allowedSources = branchRegions.stream().flatMap(Collection::stream).collect(Collectors.toSet());
        allowedSources.add(sourceNodeId);
        for (List<AiFlowConnectionDefinition> connections : connectionMap.values()) {
            for (AiFlowConnectionDefinition connection : connections) {
                if (Objects.equals(connection.getTargetId(), aggregatorId)
                        && !allowedSources.contains(connection.getSourceId())) {
                    throw FlowException.invalidFlow("变量聚合节点[" + aggregatorId + "]存在来源分支之外的入边");
                }
            }
        }
    }

    private void validateAggregatorMappings(AiNodeDefinition aggregator, List<Set<String>> branchRegions,
                                            Map<String, AiNodeDefinition> nodeMap, int branchCount) {
        AiVariableAggregatorNode config = aggregator.getVariableAggregatorParams();
        if (config.getMappings() == null || config.getMappings().isEmpty()) {
            throw FlowException.invalidFlow("变量聚合节点[" + aggregator.getId() + "]至少需要一个字段映射");
        }

        Set<String> names = new HashSet<>();
        for (AiVariableAggregatorNode.Mapping mapping : config.getMappings()) {
            if (mapping == null || mapping.getName() == null
                    || !AGGREGATOR_FIELD_PATTERN.matcher(mapping.getName()).matches()) {
                throw FlowException.invalidFlow("变量聚合节点[" + aggregator.getId() + "]的字段名必须是安全英文标识符");
            }
            if (!names.add(mapping.getName())) {
                throw FlowException.invalidFlow("变量聚合节点[" + aggregator.getId() + "]存在重复字段: " + mapping.getName());
            }
            List<AiVariableAggregatorNode.Source> sources = mapping.resolveSources();
            if (sources.isEmpty()) {
                throw FlowException.invalidFlow("变量聚合节点[" + aggregator.getId() + "]字段[" + mapping.getName()
                        + "]至少需要一个来源变量");
            }
            Set<Integer> branches = new HashSet<>();
            for (AiVariableAggregatorNode.Source item : sources) {
                if (Objects.isNull(item) || Objects.isNull(item.getBranchIndex()) || item.getBranchIndex() < 0
                        || item.getBranchIndex() >= branchCount || !branches.add(item.getBranchIndex())) {
                    throw FlowException.invalidFlow("变量聚合节点[" + aggregator.getId() + "]字段[" + mapping.getName()
                            + "]的分支索引无效");
                }
                validateMappingSource(aggregator.getId(), mapping, item.getSource(),
                        branchRegions.get(item.getBranchIndex()), nodeMap);
            }
        }
    }

    private void validateMappingSource(String aggregatorId, AiVariableAggregatorNode.Mapping mapping, String source,
                                       Set<String> branchRegion, Map<String, AiNodeDefinition> nodeMap) {
        int dotIndex = source != null ? source.indexOf('.') : -1;
        if (dotIndex <= 0 || dotIndex == source.length() - 1) {
            throw FlowException.invalidFlow("变量聚合节点[" + aggregatorId + "]字段[" + mapping.getName() + "]变量路径无效");
        }

        String sourceNodeId = source.substring(0, dotIndex);
        if (Objects.equals(aggregatorId, sourceNodeId)) {
            throw FlowException.invalidFlow("变量聚合节点[" + aggregatorId + "]字段[" + mapping.getName()
                    + "]不能引用自身结果");
        }
        if (!branchRegion.contains(sourceNodeId)) {
            throw FlowException.invalidFlow("变量聚合节点[" + aggregatorId + "]字段[" + mapping.getName()
                    + "]只能引用所属分支内的变量");
        }
        AiNodeDefinition sourceNode = nodeMap.get(sourceNodeId);
        String rootField = source.substring(dotIndex + 1).split("\\.", 2)[0];
        boolean declared = Optional.ofNullable(sourceNode.getOutputParams()).orElseGet(Collections::emptyList)
                .stream()
                .map(AiParamDefinition::getName)
                .anyMatch(rootField::equals);
        if (!declared) {
            throw FlowException.invalidFlow("变量聚合节点[" + aggregatorId + "]字段[" + mapping.getName()
                    + "]引用的输出变量不存在: " + source);
        }
    }

    private void collectTerminalEndNodeIds(String nodeId, Map<String, AiNodeDefinition> nodeMap,
                                           Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                                           Set<String> visiting, Set<String> completed, Set<String> endNodeIds) {
        if (nodeId == null || completed.contains(nodeId)) {
            return;
        }
        if (!visiting.add(nodeId)) {
            throw FlowException.invalidFlow("变量聚合后的执行路径存在循环依赖");
        }
        AiNodeDefinition node = nodeMap.get(nodeId);
        if (node == null) {
            throw FlowException.invalidFlow("变量聚合后的执行路径存在无效节点: " + nodeId);
        }
        List<AiFlowConnectionDefinition> outgoing = connectionMap.getOrDefault(nodeId, Collections.emptyList());
        if (END.equalsIgnoreCase(node.getType())) {
            if (!outgoing.isEmpty()) {
                throw FlowException.invalidFlow("结束节点[" + nodeId + "]不能存在下游连接");
            }
            endNodeIds.add(nodeId);
        }
        else {
            if (outgoing.isEmpty()) {
                throw FlowException.invalidFlow("变量聚合后的执行路径未到达结束节点，终止节点: " + nodeId);
            }
            for (AiFlowConnectionDefinition connection : outgoing) {
                collectTerminalEndNodeIds(connection.getTargetId(), nodeMap, connectionMap, visiting, completed,
                        endNodeIds);
            }
        }
        visiting.remove(nodeId);
        completed.add(nodeId);
    }

    /**
     * 校验 DSL 图结构。
     *
     * @param nodes         节点列表
     * @param nodeMap       节点映射
     * @param connectionMap 连接映射
     */
    private void validateDslGraph(List<AiNodeDefinition> nodes, Map<String, AiNodeDefinition> nodeMap,
                                  Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                                  Map<String, AiNodeDefinition> aggregatorBySourceId) {
        aggregatorBySourceId.values()
                .forEach(node -> validateVariableAggregatorNode(node, nodeMap, connectionMap, aggregatorBySourceId));
        nodes.stream()
                .filter(node -> SWITCH.equalsIgnoreCase(node.getType()))
                .filter(node -> !aggregatorBySourceId.containsKey(node.getId()))
                .forEach(node -> validateParallelSwitchNode(node, nodeMap, connectionMap));
        validateLoopNodesRecursively(nodes);
    }

    private void validateLoopNodesRecursively(List<AiNodeDefinition> nodes) {
        nodes.stream()
                .filter(node -> LOOP.equalsIgnoreCase(node.getType()))
                .forEach(this::validateLoopNode);
    }

    private void validateLoopNode(AiNodeDefinition loopNode) {
        AiLoopNode loopConfig = loopNode.getLoopParams();
        if (loopConfig == null) {
            throw FlowException.invalidFlow("循环节点[" + loopNode.getId() + "]缺少循环配置");
        }
        if (loopConfig.getMaxIterations() == null || loopConfig.getMaxIterations() <= 0) {
            throw FlowException.invalidFlow("循环节点[" + loopNode.getId() + "]最大循环次数必须大于 0");
        }
        List<AiNodeDefinition> childNodes = loopConfig.getChildNodes();
        if (childNodes == null || childNodes.isEmpty()) {
            throw FlowException.invalidFlow("循环节点[" + loopNode.getId() + "]未配置循环体节点");
        }
        if (childNodes.size() > 1) {
            throw FlowException.invalidFlow("循环节点[" + loopNode.getId()
                    + "]仅支持 1 个循环体节点，请删除多余节点");
        }
        AiNodeDefinition childNode = childNodes.get(0);
        String childNodeType = childNode != null && childNode.getType() != null
                ? childNode.getType().toLowerCase(Locale.ROOT) : null;
        if (childNodeType == null || LOOP_UNSUPPORTED_CHILD_NODE_TYPES.contains(childNodeType)) {
            throw FlowException.invalidFlow("循环节点[" + loopNode.getId()
                    + "]的循环体节点仅支持业务节点，不能选择开始、结束、分支、问题分类、变量聚合或循环节点");
        }
        validateLoopNodesRecursively(childNodes);
    }

    /**
     * 校验 switch 并行分支结构。
     *
     * @param switchNode    switch 节点
     * @param nodeMap       节点映射
     * @param connectionMap 连接映射
     */
    private void validateParallelSwitchNode(AiNodeDefinition switchNode, Map<String, AiNodeDefinition> nodeMap,
                                            Map<String, List<AiFlowConnectionDefinition>> connectionMap) {
        AiSwitchNode switchConfig = switchNode.getSwitchParams();
        if (switchConfig == null || switchConfig.getCases() == null || switchConfig.getCases().isEmpty()) {
            throw FlowException.invalidFlow("Switch节点[" + switchNode.getId() + "]缺少分支配置");
        }

        List<AiFlowConnectionDefinition> connections = connectionMap.getOrDefault(switchNode.getId(), Collections.emptyList());
        Map<Integer, List<AiFlowConnectionDefinition>> branchConnections = connections.stream()
                .collect(Collectors.groupingBy(conn -> conn.getPortIndex() != null ? conn.getPortIndex() : 0));

        for (Integer portIndex : branchConnections.keySet()) {
            if (portIndex < 0 || portIndex >= switchConfig.getCases().size()) {
                throw FlowException.invalidFlow("Switch节点[" + switchNode.getId() + "]存在超出分支范围的端口连接: " + portIndex);
            }
        }

        List<Set<String>> reachableNodes = new ArrayList<>();
        for (int index = 0; index < switchConfig.getCases().size(); index++) {
            List<AiFlowConnectionDefinition> caseConnections = branchConnections.getOrDefault(index, Collections.emptyList());
            if (caseConnections.size() != 1) {
                throw FlowException.invalidFlow("Switch节点[" + switchNode.getId() + "]的分支[" + index + "]必须且只能有一个下游连接");
            }

            String targetNodeId = caseConnections.get(0).getTargetId();
            if (!nodeMap.containsKey(targetNodeId)) {
                throw FlowException.invalidFlow("Switch节点[" + switchNode.getId() + "]的分支[" + index + "]目标节点不存在");
            }
            reachableNodes.add(collectReachableNodeIds(targetNodeId, connectionMap, new HashSet<>()));
        }

        for (int left = 0; left < reachableNodes.size(); left++) {
            for (int right = left + 1; right < reachableNodes.size(); right++) {
                Set<String> intersections = new LinkedHashSet<>(reachableNodes.get(left));
                intersections.retainAll(reachableNodes.get(right));
                if (!intersections.isEmpty()) {
                    throw FlowException.invalidFlow("Switch节点[" + switchNode.getId() + "]的并行分支禁止后续汇合，冲突节点: " +
                            intersections.iterator().next());
                }
            }
        }
    }

    /**
     * 收集节点可达子图。
     *
     * @param nodeId        起始节点ID
     * @param connectionMap 连接映射
     * @param visited       已访问节点
     * @return 可达节点集合
     */
    private Set<String> collectReachableNodeIds(String nodeId, Map<String, List<AiFlowConnectionDefinition>> connectionMap,
                                                Set<String> visited) {
        if (nodeId == null || !visited.add(nodeId)) {
            return visited;
        }

        for (AiFlowConnectionDefinition connection : connectionMap.getOrDefault(nodeId, Collections.emptyList())) {
            collectReachableNodeIds(connection.getTargetId(), connectionMap, visited);
        }
        return visited;
    }

}
