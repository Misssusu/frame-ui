package com.shiwensoft.frame.flow.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.flow.dto.Node;
import com.shiwensoft.frame.flow.dto.ProcessNodeDataDto;
import com.shiwensoft.frame.flow.entity.ProcessNodeData;

/**
 * 流程节点数据管理服务接口
 * <p>
 * 该服务负责管理流程定义中每个节点的配置数据，包括节点的属性设置、审批人配置、 表单权限、条件表达式等。这些数据是流程引擎执行时的重要依据，决定了流程节点
 * 的行为方式。节点配置随发布保存为不可变快照；设计态可查询最新版，运行期必须指定引擎定义 ID。
 * </p>
 *
 * @author Vincent
 * @since 2023-05-07
 */
public interface IProcessNodeDataService extends IService<ProcessNodeData> {

	/**
	 * 保留旧接口契约但拒绝直接修改节点配置；修改须随流程重新发布。
	 * @param processNodeDataDto 旧接口的节点数据，允许为 null；不读取也不持久化
	 * @return 说明需重新发布的失败结果，不为 null
	 */
	R saveNodeData(ProcessNodeDataDto processNodeDataDto);

	/**
	 * 按当前租户查询业务流程的最新发布配置，仅供设计态使用。 运行期必须使用 getPublishedNode，避免读取其他发布版本。
	 * @param flowId 业务流程 key，不允许为 null
	 * @param nodeId 节点 ID，不允许为空
	 * @return 最新发布节点；没有发布定义或请求的是生成节点时，结果 data 为 null
	 * @throws IllegalArgumentException 已找到定义但 nodeId 为空时抛出
	 * @throws IllegalStateException 已发布定义缺少版本快照或业务节点快照时抛出
	 */
	R<Node> getNodeData(String flowId, String nodeId);

	/**
	 * 读取指定引擎发布版本的节点快照，不回退到最新版本。
	 * @param processDefinitionId 引擎发布定义 ID，包含版本信息，非业务流程 key，不允许为空
	 * @param nodeId 节点 ID，不允许为空
	 * @return 节点配置；根快照存在且其中不包含该节点（如编译器生成节点）时，data 为 null
	 * @throws IllegalArgumentException 任一参数为空时抛出
	 * @throws IllegalStateException 根快照缺失，或根树中存在该业务节点但独立快照缺失时抛出
	 * @throws cn.hutool.json.JSONException 已保存的节点 JSON 无法解析时抛出
	 */
	R<Node> getPublishedNode(String processDefinitionId, String nodeId);

	/**
	 * 递归插入发布节点快照，使用引擎定义的 key、ID 和租户，不覆盖既有数据。 调用方必须在同一事务中部署引擎定义；此方法参与该事务，失败时整体回滚。
	 * @param definition 刚部署的引擎定义，不允许为 null，租户 ID 须为 Long 格式
	 * @param root 发起节点树，不允许为 null，ID 必须为 root；空节点和空 ID 子树跳过
	 * @throws IllegalArgumentException 定义或根节点无效、节点 ID 重复或租户 ID 非数字时抛出
	 * @throws IllegalStateException 任一节点插入数量不为一时抛出
	 * @throws org.springframework.dao.DataAccessException 插入失败或违反版本唯一约束时抛出
	 */
	void savePublishedNodes(org.flowable.engine.repository.ProcessDefinition definition, Node root);

}
