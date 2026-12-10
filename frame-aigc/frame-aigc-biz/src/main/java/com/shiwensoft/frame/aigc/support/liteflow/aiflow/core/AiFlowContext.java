package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.ExecutionStatusEnums;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowConnectionDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowDSLDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.NodeCompletion;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiLoopNode;
import lombok.Getter;
import lombok.Setter;
import reactor.core.publisher.Flux;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

/**
 * AI Flow LiteFlow 执行上下文
 * <p>
 * 继承 FlowContextHolder 保持全部流式处理能力
 * 添加 DSL 解析后的节点和连接映射，支持 LiteFlow 执行
 *
 * @author frame
 * @date 2025/12/19
 */
@Getter
@Setter
public class AiFlowContext extends FlowContextHolder {

    // ==================== DSL 映射 ====================

    /**
     * DSL 节点映射: nodeId -> AiNodeDefinition
     */
    private Map<String, AiNodeDefinition> nodeDefinitionMap = new HashMap<>();

    /**
     * 连接关系映射: sourceId -> List<Connection>
     */
    private Map<String, List<AiFlowConnectionDefinition>> connectionMap = new HashMap<>();

    // ==================== 运行时状态 ====================

    /**
     * 当前执行的节点ID
     */
    private String currentNodeId;

    /**
     * 当前执行的节点定义
     */
    private AiNodeDefinition currentNode;

    /**
     * 首个执行失败的节点ID，供错误事件定位画布节点
     */
    private volatile String failedNodeId;

    /**
     * 节点执行路径追踪
     */
    private List<String> executionPath = new java.util.concurrent.CopyOnWriteArrayList<>();

    // ==================== 流式编排 ====================

    /**
     * 编译期注入：可作为流式输出来源的节点 id 集合。
     */
    private Set<String> streamingTargets = Collections.emptySet();

    /**
     * 流式节点注册的 Flux<String>，由 End 节点订阅。
     */
    private final Map<String, Flux<String>> streamSources = new ConcurrentHashMap<>();

    /**
     * 流式节点完成态 future，由节点 onComplete 填充。
     */
    private final Map<String, CompletableFuture<NodeCompletion>> streamCompletions = new ConcurrentHashMap<>();

    /**
     * 对外输出 sink。
     */
    private FlowOutputSink outputSink;

    // ==================== 分支/循环控制 ====================

    /**
     * 分支选择记录: nodeId -> branchIndex
     */
    private Map<String, Set<Integer>> branchSelections = new ConcurrentHashMap<>();

    /**
     * Switch 并行分支同步器: sourceNodeId -> coordinator
     */
    private final Map<String, ParallelBranchCoordinator> parallelBranchCoordinators = new ConcurrentHashMap<>();

    /**
     * 当前线程所在的并行分支作用域，嵌套 Switch 使用栈保持边界。
     */
    private final ThreadLocal<Deque<ParallelBranchScope>> parallelBranchScopes =
            ThreadLocal.withInitial(ArrayDeque::new);

    /**
     * 循环当前索引: loopNodeId -> currentIndex
     */
    private Map<String, Integer> loopIndexes = new ConcurrentHashMap<>();

    /**
     * 循环最大次数: loopNodeId -> maxIterations
     */
    private Map<String, Integer> loopMaxIterations = new ConcurrentHashMap<>();

    /**
     * 循环子节点归属: childNodeId -> loopNodeId
     */
    private Map<String, String> loopParentNodeIds = new ConcurrentHashMap<>();

    /**
     * 循环结果缓存: loopNodeId -> iteration results
     */
    private Map<String, List<Object>> loopResults = new ConcurrentHashMap<>();

    // ==================== 构造函数 ====================

    /**
     * 构造函数
     *
     * @param flowId 流程ID
     * @param type   流程类型
     */
    public AiFlowContext(Long flowId, String type) {
        super(flowId, type);
    }

    // ==================== DSL 初始化 ====================

    /**
     * 从 DSL 定义初始化上下文
     *
     * @param dsl DSL 定义
     */
    public void initFromDSL(AiFlowDSLDefinition dsl) {
        if (dsl == null) {
            return;
        }

        // 构建节点映射: nodeId -> AiNodeDefinition (递归处理循环子节点)
        this.nodeDefinitionMap = new HashMap<>();
        this.loopParentNodeIds = new ConcurrentHashMap<>();
        this.loopResults = new ConcurrentHashMap<>();
        if (dsl.getNodes() != null) {
            for (AiNodeDefinition node : dsl.getNodes()) {
                addNodeAndChildren(node, null);
            }
        }

        // 构建连接映射: sourceId -> List<Connection> (按 portIndex 排序)
        if (dsl.getConnections() != null) {
            this.connectionMap = dsl.getConnections()
                    .stream()
                    .collect(Collectors.groupingBy(AiFlowConnectionDefinition::getSourceId, Collectors.collectingAndThen(
                            Collectors.toList(),
                            list -> list.stream()
                                    .sorted(Comparator
                                            .comparingInt(c -> c.getPortIndex() != null ? c.getPortIndex() : 0))
                                    .collect(Collectors.toList()))));
        }
    }

    /**
     * 递归添加节点及其子节点到映射
     * <p>
     * 处理循环节点内的子节点，确保所有节点都被注册
     *
     * @param node 节点定义
     */
    private void addNodeAndChildren(AiNodeDefinition node, String loopNodeId) {
        if (node == null || node.getId() == null) {
            return;
        }

        // 添加当前节点
        nodeDefinitionMap.put(node.getId(), node);
        if (loopNodeId != null) {
            loopParentNodeIds.put(node.getId(), loopNodeId);
        }

        // 如果是循环节点，递归添加子节点
        if (node.getLoopParams() != null && node.getLoopParams().getChildNodes() != null) {
            for (AiNodeDefinition childNode : node.getLoopParams().getChildNodes()) {
                addNodeAndChildren(childNode, node.getId());
            }
        }
    }

    // ==================== 节点访问 ====================

    /**
     * 获取节点定义
     *
     * @param nodeId 节点ID
     * @return 节点定义
     */
    public AiNodeDefinition getNodeDefinition(String nodeId) {
        return nodeDefinitionMap.get(nodeId);
    }

    /**
     * 记录首个失败节点，后续失败不覆盖
     *
     * @param nodeId 失败节点ID
     */
    public synchronized void markNodeFailed(String nodeId) {
        if (failedNodeId == null) {
            failedNodeId = nodeId;
        }
    }

    /**
     * 设置当前执行节点ID
     *
     * @param nodeId 节点ID
     */
    public void setCurrentNodeId(String nodeId) {
        this.currentNodeId = nodeId;
        this.currentNode = nodeDefinitionMap.get(nodeId);
        if (nodeId != null && !executionPath.contains(nodeId)) {
            this.executionPath.add(nodeId);
        }
    }

    /**
     * 获取节点的所有后续连接
     *
     * @param sourceNodeId 源节点ID
     * @return 连接列表
     */
    public List<AiFlowConnectionDefinition> getOutgoingConnections(String sourceNodeId) {
        return connectionMap.getOrDefault(sourceNodeId, Collections.emptyList());
    }

    /**
     * 获取分支节点的下一个目标节点ID
     *
     * @param sourceNodeId 源节点ID
     * @param branchIndex  分支索引
     * @return 目标节点ID，未找到返回 null
     */
    public String getNextNodeIdForBranch(String sourceNodeId, int branchIndex) {
        List<AiFlowConnectionDefinition> connections = connectionMap.get(sourceNodeId);
        if (connections == null || connections.isEmpty()) {
            return null;
        }

        return connections.stream()
                .filter(conn -> branchIndex == (conn.getPortIndex() != null ? conn.getPortIndex() : 0))
                .findFirst()
                .map(AiFlowConnectionDefinition::getTargetId)
                .orElse(null);
    }

    /**
     * 获取普通节点的下一个目标节点ID（非分支节点）
     *
     * @param sourceNodeId 源节点ID
     * @return 目标节点ID，未找到返回 null
     */
    public String getNextNodeId(String sourceNodeId) {
        List<AiFlowConnectionDefinition> connections = connectionMap.get(sourceNodeId);
        if (connections == null || connections.isEmpty()) {
            return null;
        }
        return connections.get(0).getTargetId();
    }

    // ==================== 分支控制 ====================

    /**
     * 记录分支选择
     *
     * @param nodeId      节点ID
     * @param branchIndex 选择的分支索引
     */
    public void recordBranchSelection(String nodeId, int branchIndex) {
        recordBranchSelections(nodeId, Collections.singleton(branchIndex));
    }

    /**
     * 获取分支选择
     *
     * @param nodeId 节点ID
     * @return 分支索引，未记录返回 null
     */
    public Integer getBranchSelection(String nodeId) {
        Set<Integer> selections = branchSelections.get(nodeId);
        if (selections == null || selections.isEmpty()) {
            return null;
        }
        return selections.iterator().next();
    }

    /**
     * 记录多个分支选择。
     *
     * @param nodeId        节点ID
     * @param branchIndexes 选择的分支索引集合
     */
    public void recordBranchSelections(String nodeId, Collection<Integer> branchIndexes) {
        if (branchIndexes == null || branchIndexes.isEmpty()) {
            this.branchSelections.remove(nodeId);
            setBranchStatuses(nodeId, Collections.emptySet());
            return;
        }
        LinkedHashSet<Integer> selections = new LinkedHashSet<>(branchIndexes);
        this.branchSelections.put(nodeId, Collections.unmodifiableSet(selections));
        setBranchStatuses(nodeId, selections);
    }

    /**
     * 获取全部分支选择。
     *
     * @param nodeId 节点ID
     * @return 分支索引集合
     */
    public Set<Integer> getBranchSelections(String nodeId) {
        return branchSelections.getOrDefault(nodeId, Collections.emptySet());
    }

    /**
     * 进入一个 Switch 并行分支。
     */
    public void enterParallelBranch(String sourceNodeId, int branchIndex, int branchCount, boolean interruptible) {
        ParallelBranchCoordinator coordinator = getParallelBranchCoordinator(sourceNodeId, branchCount);
        coordinator.register(branchIndex, Thread.currentThread(), interruptible);
        parallelBranchScopes.get().push(new ParallelBranchScope(sourceNodeId, branchIndex, branchCount));
    }

    /**
     * 等待同一 Switch 的全部配置分支完成。未激活分支也会到达该屏障，避免零命中时阻塞。
     */
    public void awaitParallelBranches(String sourceNodeId, int branchIndex, int branchCount, long timeout,
                                      TimeUnit timeUnit) throws Exception {
        ParallelBranchCoordinator coordinator = getParallelBranchCoordinator(sourceNodeId, branchCount);
        coordinator.arriveAndAwait(sourceNodeId, branchIndex, timeout, timeUnit);
    }

    /**
     * 标记指定 Switch 的并行分支失败并唤醒屏障等待者。
     */
    public void failParallelBranches(String sourceNodeId, int branchCount, Exception failure) {
        getParallelBranchCoordinator(sourceNodeId, branchCount);
        parallelBranchCoordinators.values().forEach(coordinator -> coordinator.fail(failure));
    }

    /**
     * 将当前线程所处分支标记为失败。
     */
    public void failCurrentParallelBranch(Exception failure) {
        ParallelBranchScope scope = parallelBranchScopes.get().peek();
        if (scope != null) {
            failParallelBranches(scope.sourceNodeId(), scope.branchCount(), failure);
        }
    }

    /**
     * 若当前并行分支已被兄弟分支取消，则在下一个业务节点启动前停止执行。
     */
    public void throwIfCurrentParallelBranchFailed() throws Exception {
        ParallelBranchScope scope = parallelBranchScopes.get().peek();
        if (scope == null) {
            return;
        }
        Exception failure = getParallelBranchCoordinator(scope.sourceNodeId(), scope.branchCount()).getFailure();
        if (failure != null) {
            throw failure;
        }
    }

    /**
     * 获取指定 Switch 已记录的首个分支异常。
     */
    public Exception getParallelBranchFailure(String sourceNodeId, int branchCount) {
        return getParallelBranchCoordinator(sourceNodeId, branchCount).getFailure();
    }

    /**
     * 离开当前线程的并行分支作用域。
     */
    public void exitParallelBranch(String sourceNodeId) {
        Deque<ParallelBranchScope> scopes = parallelBranchScopes.get();
        if (!scopes.isEmpty() && Objects.equals(scopes.peek().sourceNodeId(), sourceNodeId)) {
            ParallelBranchScope scope = scopes.pop();
            getParallelBranchCoordinator(scope.sourceNodeId(), scope.branchCount())
                    .unregister(scope.branchIndex(), Thread.currentThread());
        }
        else {
            scopes.removeIf(scope -> {
                if (!Objects.equals(scope.sourceNodeId(), sourceNodeId)) {
                    return false;
                }
                getParallelBranchCoordinator(scope.sourceNodeId(), scope.branchCount())
                        .unregister(scope.branchIndex(), Thread.currentThread());
                return true;
            });
        }
        if (scopes.isEmpty()) {
            parallelBranchScopes.remove();
        }
    }

    private ParallelBranchCoordinator getParallelBranchCoordinator(String sourceNodeId, int branchCount) {
        ParallelBranchCoordinator coordinator = parallelBranchCoordinators.computeIfAbsent(sourceNodeId,
                key -> new ParallelBranchCoordinator(branchCount));
        if (coordinator.getBranchCount() != branchCount) {
            throw new IllegalStateException("Switch节点[" + sourceNodeId + "]的并行分支数量不一致");
        }
        return coordinator;
    }

    // ==================== 循环控制 ====================

    /**
     * 初始化循环节点
     *
     * @param loopNodeId    循环节点ID
     * @param maxIterations 最大迭代次数
     */
    public void initLoop(String loopNodeId, int maxIterations) {
        loopIndexes.put(loopNodeId, -1);
        loopMaxIterations.put(loopNodeId, maxIterations);
        loopResults.put(loopNodeId, Collections.synchronizedList(new ArrayList<>()));
        setVariable(loopNodeId, FlowConstant.RESULTS, List.of());
        setVariable("loop", FlowConstant.TOTAL, maxIterations);
    }

    @Override
    public void addExecutedNode(AiNodeDefinition node) {
        // 循环体复用节点实例，记录本次执行字段，避免后续迭代替换历史状态和输出。
        // 父循环保留原引用，results 仍由 recordLoopResult 持续更新。
        super.addExecutedNode(loopParentNodeIds.containsKey(node.getId())
                ? BeanUtil.copyProperties(node, AiNodeDefinition.class) : node);
    }

    public void recordLoopResult(String nodeId, Dict output) {
        String loopNodeId = loopParentNodeIds.get(nodeId);
        if (loopNodeId == null || output == null || output.isEmpty()) {
            return;
        }

        List<Object> results = loopResults.computeIfAbsent(loopNodeId,
                key -> Collections.synchronizedList(new ArrayList<>()));
        List<Object> snapshot;
        synchronized (results) {
            results.add(extractLoopResult(output));
            snapshot = new ArrayList<>(results);
        }
        setVariable(loopNodeId, FlowConstant.RESULTS, snapshot);

        AiNodeDefinition loopNode = nodeDefinitionMap.get(loopNodeId);
        if (loopNode != null && loopNode.getOutput() != null) {
            loopNode.getOutput().put(FlowConstant.RESULTS, snapshot);
        }
    }

    private Object extractLoopResult(Dict output) {
        if (output.containsKey(FlowConstant.RESULT)) {
            return output.get(FlowConstant.RESULT);
        }
        if (output.containsKey(FlowConstant.CONTENT)) {
            return output.get(FlowConstant.CONTENT);
        }
        return new LinkedHashMap<>(output);
    }

    /**
     * 增加循环索引并返回是否继续
     *
     * @param loopNodeId 循环节点ID
     * @return true 继续循环，false 结束循环
     */
    public boolean incrementLoopAndContinue(String loopNodeId) {
        int current = loopIndexes.getOrDefault(loopNodeId, -1) + 1;
        int max = loopMaxIterations.getOrDefault(loopNodeId, 0);
        loopIndexes.put(loopNodeId, current);

        // 设置循环变量供子节点使用
        setVariable("loop", "index", current);
        setVariable(loopNodeId, "currentIndex", current);

        return current < max;
    }

    /**
     * 同步 LiteFlow 当前循环索引到 AI Flow 变量上下文，供循环体子节点通过 inputParams 引用。
     *
     * @param childNodeId 循环体子节点ID
     * @param loopIndex   LiteFlow 当前循环索引
     */
    public void syncLoopVariables(String childNodeId, Integer loopIndex) {
        String loopNodeId = loopParentNodeIds.get(childNodeId);
        if (loopNodeId == null || loopIndex == null) {
            return;
        }

        loopIndexes.put(loopNodeId, loopIndex);
        Integer total = loopMaxIterations.get(loopNodeId);
        if (total != null) {
            setVariable("loop", FlowConstant.TOTAL, total);
        }
        setVariable(loopNodeId, "currentIndex", loopIndex);

        String iterationVarName = resolveIterationVarName(loopNodeId);
        if (!FlowConstant.TOTAL.equals(iterationVarName)) {
            setVariable("loop", iterationVarName, loopIndex);
        }
        if (!FlowConstant.INDEX.equals(iterationVarName)) {
            setVariable("loop", FlowConstant.INDEX, loopIndex);
        }
    }

    private String resolveIterationVarName(String loopNodeId) {
        AiNodeDefinition loopNode = nodeDefinitionMap.get(loopNodeId);
        AiLoopNode loopParams = loopNode != null ? loopNode.getLoopParams() : null;
        if (loopParams == null || StrUtil.isBlank(loopParams.getIterationVarName())) {
            return FlowConstant.INDEX;
        }
        return loopParams.getIterationVarName();
    }

    /**
     * 获取当前循环索引
     *
     * @param loopNodeId 循环节点ID
     * @return 当前索引
     */
    public int getLoopIndex(String loopNodeId) {
        return loopIndexes.getOrDefault(loopNodeId, 0);
    }

    /**
     * 重置循环状态
     *
     * @param loopNodeId 循环节点ID
     */
    public void resetLoop(String loopNodeId) {
        loopIndexes.remove(loopNodeId);
        loopMaxIterations.remove(loopNodeId);
    }

    // ==================== 工具方法 ====================

    /**
     * 检查节点是否已执行
     *
     * @param nodeId 节点ID
     * @return true 已执行
     */
    public boolean isNodeExecuted(String nodeId) {
        return executionPath.contains(nodeId);
    }

    /**
     * 获取执行路径的副本
     *
     * @return 执行路径列表
     */
    public List<String> getExecutionPathCopy() {
        return new ArrayList<>(executionPath);
    }

    /**
     * 清除执行路径（用于重试场景）
     */
    public void clearExecutionPath() {
        executionPath.clear();
    }

    public void registerStreamSource(String nodeId, Flux<String> flux) {
        this.streamSources.put(nodeId, flux);
        this.streamCompletions.putIfAbsent(nodeId, new CompletableFuture<>());
    }

    public void completeStreamingNode(String nodeId, NodeCompletion comp) {
        AiNodeDefinition node = comp.node();
        node.setStatus(ExecutionStatusEnums.SUCCESS.getValue());
        node.setDuration(comp.duration());
        node.setOutput(comp.output());
        if (comp.tokens() != null && comp.tokens() > 0) {
            node.setTokens(comp.tokens());
            this.addTokens(comp.tokens());
        }
        this.addExecutedNode(node);
        this.setVariables(nodeId, comp.output());
        this.recordLoopResult(nodeId, comp.output());
        if (this.outputSink != null) {
            this.outputSink.nodeDone(node, comp.tokens(), comp.duration());
        }
    }

    public void failStreamingNode(String nodeId, Throwable err) {
        AiNodeDefinition node = this.getNodeDefinitionMap().get(nodeId);
        if (node == null) {
            return;
        }
        node.setStatus(ExecutionStatusEnums.ERROR.getValue());
        node.setError(err.getMessage());
        this.addExecutedNode(node);
        if (this.outputSink != null) {
            this.outputSink.nodeDone(node, null, node.getDuration());
        }
    }

    private record ParallelBranchScope(String sourceNodeId, int branchIndex, int branchCount) {
    }

    private static final class ParallelBranchCoordinator {

        private final int branchCount;

        private final CountDownLatch completed;

        private final Set<Integer> arrivedBranches = ConcurrentHashMap.newKeySet();

        private final AtomicReference<Exception> failure = new AtomicReference<>();

        private final Map<Integer, BranchThread> runningThreads = new ConcurrentHashMap<>();

        private ParallelBranchCoordinator(int branchCount) {
            if (branchCount <= 0) {
                throw new IllegalArgumentException("并行分支数量必须大于0");
            }
            this.branchCount = branchCount;
            this.completed = new CountDownLatch(branchCount);
        }

        private int getBranchCount() {
            return branchCount;
        }

        private Exception getFailure() {
            return failure.get();
        }

        private void register(int branchIndex, Thread thread, boolean interruptible) {
            runningThreads.put(branchIndex, new BranchThread(thread, interruptible));
        }

        private void unregister(int branchIndex, Thread thread) {
            runningThreads.computeIfPresent(branchIndex,
                    (index, branchThread) -> branchThread.thread() == thread ? null : branchThread);
        }

        private void arriveAndAwait(String sourceNodeId, int branchIndex, long timeout, TimeUnit timeUnit)
                throws Exception {
            if (arrivedBranches.add(branchIndex)) {
                completed.countDown();
            }
            try {
                if (!completed.await(timeout, timeUnit)) {
                    FlowException timeoutException = FlowException.nodeError(sourceNodeId, "并行分支等待超时");
                    fail(timeoutException);
                    throw timeoutException;
                }
            }
            catch (InterruptedException exception) {
                Exception branchFailure = failure.get();
                if (branchFailure != null) {
                    throw branchFailure;
                }
                Thread.currentThread().interrupt();
                FlowException interruptedException = FlowException.nodeError(sourceNodeId, "并行分支等待被中断");
                fail(interruptedException);
                throw interruptedException;
            }
            Exception branchFailure = failure.get();
            if (branchFailure != null) {
                throw branchFailure;
            }
        }

        private void fail(Exception exception) {
            boolean firstFailure = failure.compareAndSet(null, exception);
            while (completed.getCount() > 0) {
                completed.countDown();
            }
            if (firstFailure) {
                Thread currentThread = Thread.currentThread();
                runningThreads.values().stream()
                        .filter(BranchThread::interruptible)
                        .map(BranchThread::thread)
                        .filter(thread -> thread != currentThread)
                        .forEach(Thread::interrupt);
            }
        }

        private record BranchThread(Thread thread, boolean interruptible) {
        }

    }

}
