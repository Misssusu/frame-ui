package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import cn.hutool.core.bean.BeanPath;
import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.StringPool;
import com.shiwensoft.frame.aigc.dto.AiFlowExecuteDTO;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import lombok.Data;
import lombok.experimental.FieldNameConstants;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * AI工作流执行上下文持有者 用于在整个流程执行过程中维护和传递上下文信息 包括变量存储、参数传递、节点执行状态跟踪等功能
 *
 * @author frame
 * @date 2025/03/03
 */
@Data
@FieldNameConstants
public class FlowContextHolder {

    /**
     * 工作流ID - 当前执行的流程唯一标识
     */
    private final Long flowId;

    /**
     * 工作流类型 - 标识流程的业务类型
     */
    private final String type;

    /**
     * 会话ID - 用于标识一次完整的对话或执行会话
     */
    private String conversationId;

    /**
     * 环境变量 - 存储流程级别的全局配置和环境信息
     */
    private Map<String, Object> envs;

    /**
     * 变量映射 - 存储每个节点执行完毕后的返回值集合 格式：nodeId.variableName -> value
     */
    private final Map<String, Object> variables;

    /**
     * 参数映射 - 调用接口时传递的完整参数集合 用于存储流程启动时的输入参数
     */
    private final Map<String, Object> parameters;

    /**
     * 分支状态 - 记录各个分支节点的激活状态 用于switch节点记录选择了哪个分支
     */
    private final Map<String, Set<Integer>> activeBranches;

    /**
     * AI流程执行数据传输对象 - 包含流程执行的详细信息
     */
    private AiFlowExecuteDTO aiFlowExecuteDTO;

    /**
     * 已执行的节点列表 - 按执行顺序记录所有已处理的节点
     */
    private List<AiNodeDefinition> executedNodes = new CopyOnWriteArrayList<>();

    /**
     * Token使用量 - 累计消耗的Token总数
     */
    private long totalTokens;

    /**
     * 开始时间 - 流程开始执行的时间戳
     */
    private final long startTime;

    /**
     * 构造函数 - 初始化流程上下文
     *
     * @param flowId 流程ID
     * @param type   流程类型
     */
    public FlowContextHolder(Long flowId, String type) {
        this.flowId = flowId;
        this.type = type;
        this.variables = Collections.synchronizedMap(new HashMap<>());
        this.parameters = Collections.synchronizedMap(new HashMap<>());
        this.activeBranches = new ConcurrentHashMap<>();
        this.startTime = System.currentTimeMillis();
    }

    /**
     * 获取节点变量名 - 生成带节点ID前缀的完整变量名
     *
     * @param nodeId 节点ID
     * @param key    变量名
     * @return 变量名(格式：nodeId.key)
     */
    public String getNodeKey(String nodeId, String key) {
        return nodeId + StringPool.DOT + key;
    }

    /**
     * 获取变量值 - 支持多种来源的变量获取
     *
     * @param key 变量名(可包含节点ID前缀，支持 nodeId.field.property 多级点路径)
     * @return 变量值，按优先级从variables、parameters、envs中查找
     */
    public Object getVariable(String key) {
        Object obj = variables.get(key);
        // 如果变量值为空且变量名不包含节点ID前缀，则直接返回变量名本身(用户手动输入固定数值的情况)
        if (obj == null && !StrUtil.containsAnyIgnoreCase(key, StringPool.DOT)) {
            return key;
        }

        // 多级点路径解析：nodeId.field.property，例如 node1.result.a
        if (obj == null) {
            obj = resolvePathVariable(key);
        }

        if (obj == null) {
            return parameters.get(key) == null ? envs.get(key) : parameters.get(key);
        }
        return obj;
    }

    /**
     * 解析多级路径变量 - 前两段作为 nodeId.field 读取节点输出，剩余段按对象属性或数组下标继续取值
     *
     * @param key 形如 nodeId.field.a.b 的变量路径
     * @return 属性值，未命中返回 null
     */
    private Object resolvePathVariable(String key) {
        List<String> segments = BeanPath.create(key).getPatternParts();
        if (segments.size() <= 2) {
            return null;
        }
        Object base = variables.get(getNodeKey(segments.get(0), segments.get(1)));
        if (base == null) {
            return null;
        }
        String propertyPath = String.join(StringPool.DOT, segments.subList(2, segments.size()));
        return VariablePathResolver.readPath(base, propertyPath);
    }

    /**
     * 判断节点输出变量是否真实存在，不使用固定值、参数或环境变量回退。
     *
     * @param key 完整变量路径
     * @return 变量存在返回 true，变量值为 null 时仍返回 true
     */
    public boolean hasStoredVariable(String key) {
        synchronized (variables) {
            if (variables.containsKey(key)) {
                return true;
            }
            List<String> segments = BeanPath.create(key).getPatternParts();
            if (segments.size() <= 2) {
                return false;
            }
            String baseKey = getNodeKey(segments.get(0), segments.get(1));
            if (!variables.containsKey(baseKey)) {
                return false;
            }
            String propertyPath = String.join(StringPool.DOT, segments.subList(2, segments.size()));
            return VariablePathResolver.hasPath(variables.get(baseKey), propertyPath);
        }
    }

    /**
     * 读取真实存储的节点输出变量，不使用其他变量来源回退。
     *
     * @param key 完整变量路径
     * @return 变量值
     */
    public Object getStoredVariable(String key) {
        synchronized (variables) {
            if (variables.containsKey(key)) {
                return variables.get(key);
            }
            return resolvePathVariable(key);
        }
    }

    /**
     * 获取并发安全的变量快照。
     *
     * @return 当前变量副本
     */
    public Map<String, Object> getVariablesSnapshot() {
        synchronized (variables) {
            return new HashMap<>(variables);
        }
    }

    /**
     * 获取变量值 - 根据节点ID和变量名获取
     *
     * @param nodeId 节点ID
     * @param key    变量名
     * @return 变量值
     */
    public Object getVariable(String nodeId, String key) {
        return variables.get(getNodeKey(nodeId, key));
    }

    /**
     * 设置变量值 - 直接设置完整的变量名和值
     *
     * @param key   变量名
     * @param value 变量值
     */
    public void setVariable(String key, Object value) {
        variables.put(key, value);
    }

    /**
     * 设置变量值 - 根据节点ID设置变量
     *
     * @param nodeId 节点ID
     * @param key    变量名
     * @param value  变量值
     */
    public void setVariable(String nodeId, String key, Object value) {
        variables.put(getNodeKey(nodeId, key), value);
    }

    /**
     * 批量设置变量值 - 一次性设置多个变量
     *
     * @param nodeId 节点ID
     * @param kv     变量集合
     */
    public void setVariables(String nodeId, Dict kv) {
        kv.forEach((k, v) -> variables.put(getNodeKey(nodeId, k), v));
    }

    /**
     * 获取参数值 - 获取流程启动参数
     *
     * @param key 参数名
     * @return 参数值
     */
    public Object getParameter(String key) {
        return parameters.get(key);
    }

    /**
     * 设置参数值 - 设置单个参数
     *
     * @param key   参数名
     * @param value 参数值
     */
    public void setParameter(String key, Object value) {
        parameters.put(key, value);
    }

    /**
     * 批量设置参数值 - 一次性设置多个参数
     *
     * @param kv 参数集合
     */
    public void setParameters(Dict kv) {
        parameters.putAll(kv);
    }

    /**
     * 获取分支状态 - 获取指定节点的分支选择
     *
     * @param nodeId 节点ID
     * @return 分支索引
     */
    public Integer getBranchStatus(String nodeId) {
        Set<Integer> statuses = activeBranches.get(nodeId);
        if (statuses == null || statuses.isEmpty()) {
            return null;
        }
        return statuses.iterator().next();
    }

    /**
     * 设置分支状态 - 记录节点选择的分支
     *
     * @param nodeId 节点ID
     * @param status 分支索引
     */
    public void setBranchStatus(String nodeId, Integer status) {
        if (status == null) {
            activeBranches.remove(nodeId);
            return;
        }
        activeBranches.put(nodeId, Collections.unmodifiableSet(new LinkedHashSet<>(Collections.singleton(status))));
    }

    /**
     * 获取全部激活分支索引。
     *
     * @param nodeId 节点ID
     * @return 分支索引集合
     */
    public Set<Integer> getBranchStatuses(String nodeId) {
        return activeBranches.getOrDefault(nodeId, Collections.emptySet());
    }

    /**
     * 批量设置分支状态。
     *
     * @param nodeId   节点ID
     * @param statuses 分支索引集合
     */
    public void setBranchStatuses(String nodeId, Collection<Integer> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            activeBranches.remove(nodeId);
            return;
        }
        activeBranches.put(nodeId, Collections.unmodifiableSet(new LinkedHashSet<>(statuses)));
    }

    /**
     * 判断指定分支是否激活。
     *
     * @param nodeId      节点ID
     * @param branchIndex 分支索引
     * @return true 表示已激活
     */
    public boolean hasBranchStatus(String nodeId, Integer branchIndex) {
        if (branchIndex == null) {
            return false;
        }
        return getBranchStatuses(nodeId).contains(branchIndex);
    }

    /**
     * 增加Token使用量 - 累加Token消耗
     *
     * @param tokens Token数量
     */
    public synchronized void addTokens(long tokens) {
        this.totalTokens += tokens;
    }

    /**
     * 获取执行时长 - 计算从开始到当前的执行时间
     *
     * @return 执行时长(毫秒)
     */
    public long getDuration() {
        return System.currentTimeMillis() - startTime;
    }

    /**
     * 获取执行结果 - 获取流程的最终执行结果
     *
     * @return 执行结果对象
     */
    public Object getResult() {
        return variables.get(FlowConstant.RESULT);
    }

    /**
     * 添加已执行节点(静默添加,不发送SSE更新)
     *
     * @param node 已执行的节点
     */
    public void addExecutedNode(AiNodeDefinition node) {
        this.executedNodes.add(node);
    }

}
