package com.shiwensoft.frame.flow.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.flow.dto.Node;
import com.shiwensoft.frame.flow.dto.ProcessNodeDataDto;
import com.shiwensoft.frame.flow.entity.ProcessNodeData;
import com.shiwensoft.frame.flow.mapper.ProcessNodeDataMapper;
import com.shiwensoft.frame.flow.service.IProcessNodeDataService;
import lombok.RequiredArgsConstructor;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.ProcessDefinition;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** 已发布节点配置按引擎定义 ID 隔离，不允许原地修改。 */
@Service
@RequiredArgsConstructor
public class ProcessNodeDataServiceImpl extends ServiceImpl<ProcessNodeDataMapper, ProcessNodeData>
		implements IProcessNodeDataService {

	private final RepositoryService repositoryService;

	/**
	 * {@inheritDoc}
	 */
	@Override
	public R saveNodeData(ProcessNodeDataDto processNodeDataDto) {
		return R.failed("不允许直接修改已发布节点配置，请编辑流程后重新发布");
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public R<Node> getNodeData(String flowId, String nodeId) {
		ProcessDefinition definition = repositoryService.createProcessDefinitionQuery()
			.processDefinitionKey(flowId)
			.processDefinitionTenantId(String.valueOf(TenantContextHolder.getTenantId()))
			.latestVersion()
			.singleResult();
		if (Objects.isNull(definition)) {
			return R.ok(null);
		}
		return getPublishedNode(definition.getId(), nodeId);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public R<Node> getPublishedNode(String processDefinitionId, String nodeId) {
		if (StrUtil.hasBlank(processDefinitionId, nodeId)) {
			throw new IllegalArgumentException("查询已发布节点必须指定流程定义 ID 和节点 ID");
		}
		ProcessNodeData data = this.lambdaQuery()
			.eq(ProcessNodeData::getProcessDefinitionId, processDefinitionId)
			.eq(ProcessNodeData::getNodeId, nodeId)
			.one();
		if (Objects.nonNull(data)) {
			return R.ok(JSONUtil.toBean(data.getData(), Node.class));
		}
		// start、网关汇聚及审批后的服务任务由编译器生成，没有业务节点配置。
		ProcessNodeData root = this.lambdaQuery()
			.eq(ProcessNodeData::getProcessDefinitionId, processDefinitionId)
			.eq(ProcessNodeData::getNodeId, "root")
			.one();
		if (Objects.isNull(root)) {
			throw new IllegalStateException("流程定义 " + processDefinitionId + " 缺少节点版本快照，请先核对并迁移存量配置");
		}
		if (containsNode(JSONUtil.toBean(root.getData(), Node.class), nodeId)) {
			throw new IllegalStateException("流程定义 " + processDefinitionId + " 缺少节点版本快照：" + nodeId);
		}
		return R.ok(null);
	}

	private boolean containsNode(Node node, String nodeId) {
		if (Objects.isNull(node)) {
			return false;
		}
		if (nodeId.equals(node.getId())) {
			return true;
		}
		if (Objects.nonNull(node.getConditionNodes())) {
			for (Node branch : node.getConditionNodes()) {
				if (containsNode(branch, nodeId)) {
					return true;
				}
			}
		}
		return containsNode(node.getChildren(), nodeId);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public void savePublishedNodes(ProcessDefinition definition, Node root) {
		if (Objects.isNull(definition) || Objects.isNull(root) || !"root".equals(root.getId())) {
			throw new IllegalArgumentException("发布流程缺少定义或发起节点");
		}
		List<ProcessNodeData> nodes = new ArrayList<>();
		collectNodes(definition, root, new HashSet<>(), nodes);
		// 数据库唯一约束防止同一版本被重复写入，禁止删除或覆盖已有快照。
		if (!saveBatch(nodes)) {
			throw new IllegalStateException("保存节点版本快照失败");
		}
	}

	private void collectNodes(ProcessDefinition definition, Node node, Set<String> ids, List<ProcessNodeData> nodes) {
		if (Objects.isNull(node) || StrUtil.isBlank(node.getId())) {
			return;
		}
		if (!ids.add(node.getId())) {
			throw new IllegalArgumentException("流程节点 ID 重复：" + node.getId());
		}
		ProcessNodeData data = new ProcessNodeData();
		data.setProcessDefinitionId(definition.getId());
		data.setFlowId(definition.getKey());
		data.setTenantId(Long.valueOf(definition.getTenantId()));
		data.setNodeId(node.getId());
		data.setData(JSONUtil.toJsonStr(node));
		nodes.add(data);
		if (Objects.nonNull(node.getConditionNodes())) {
			for (Node branch : node.getConditionNodes()) {
				collectNodes(definition, branch, ids, nodes);
			}
		}
		collectNodes(definition, node.getChildren(), ids, nodes);
	}

}
