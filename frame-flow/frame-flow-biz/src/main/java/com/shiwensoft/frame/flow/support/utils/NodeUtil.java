package com.shiwensoft.frame.flow.support.utils;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.flow.constant.NodeTypeEnum;
import com.shiwensoft.frame.flow.constant.ProcessInstanceConstant;
import com.shiwensoft.frame.flow.dto.Node;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 流程节点工具类
 * <p>
 * 提供流程节点的常用操作方法，包括节点遍历、节点查找、节点构建等功能。 主要用于处理流程定义的树形结构，支持条件分支和并行分支的递归处理。
 * </p>
 *
 * @author frame
 */
public class NodeUtil {

	/**
	 * 发布时递归修改节点及条件分支的权限映射，为当前表单中未配置权限的字段补齐 EDIT。 已配置的非空权限保持不变；支持表单 children 中的嵌套字段。
	 * @param node 待固化的节点树；为 null 时不执行任何操作
	 * @param formItems 表单字段 JSON 数组；为 null、空串或空白时只复制已有权限
	 * @throws cn.hutool.json.JSONException 表单内容不能解析为 JSON 数组时抛出；此前已处理的节点不会恢复
	 */
	public static void snapshotFormPermissions(Node node, String formItems) {
		if (Objects.isNull(node)) {
			return;
		}
		node.setFormPerms(formPermissions(node, formItems, ProcessInstanceConstant.FormPermClass.EDIT));
		if (Objects.nonNull(node.getConditionNodes())) {
			for (Node branch : node.getConditionNodes()) {
				snapshotFormPermissions(branch, formItems);
			}
		}
		snapshotFormPermissions(node.getChildren(), formItems);
	}

	/**
	 * 复制发布时的字段权限，为当前表单中快照未声明的字段补齐 HIDE，不修改节点原有映射。 同时处理表单 children 中的嵌套字段，并保留已有非空权限。
	 * @param node 已发布节点，不允许为 null；其权限映射允许为 null
	 * @param formItems 当前表单字段 JSON 数组；为 null、空串或空白时仅返回已有权限的副本
	 * @return 独立、可修改的字段权限映射，不为 null
	 * @throws NullPointerException node 为 null 时抛出
	 * @throws cn.hutool.json.JSONException 表单内容不能解析为 JSON 数组时抛出
	 */
	public static Map<String, String> publishedFormPermissions(Node node, String formItems) {
		return formPermissions(node, formItems, ProcessInstanceConstant.FormPermClass.HIDE);
	}

	private static Map<String, String> formPermissions(Node node, String formItems, String defaultPermission) {
		Map<String, String> permissions = new HashMap<>();
		if (Objects.nonNull(node.getFormPerms())) {
			permissions.putAll(node.getFormPerms());
		}
		if (StrUtil.isNotBlank(formItems)) {
			fillMissingPermissions(JSONUtil.parseArray(formItems), permissions, defaultPermission);
		}
		return permissions;
	}

	private static void fillMissingPermissions(JSONArray items, Map<String, String> permissions,
			String defaultPermission) {
		for (int i = 0; i < items.size(); i++) {
			JSONObject item = items.getJSONObject(i);
			String field = item.getStr("field");
			if (StrUtil.isNotBlank(field) && StrUtil.isBlank(permissions.get(field))) {
				permissions.put(field, defaultPermission);
			}
			JSONArray children = item.getJSONArray("children");
			if (Objects.nonNull(children)) {
				fillMissingPermissions(children, permissions, defaultPermission);
			}
		}
	}

	/**
	 * 从流程定义ID中提取流程ID
	 * <p>
	 * Flowable引擎的流程定义ID格式为：flowId:version:deploymentId 该方法提取冒号前的flowId部分
	 * </p>
	 * @param processDefinitionId Flowable引擎的流程定义ID
	 * @return 流程ID
	 */
	public static String getFlowId(String processDefinitionId) {
		return StrUtil.subBefore(processDefinitionId, ":", false);
	}

	/**
	 * 判断节点完成回调地址是否使用 HTTP(S)；发布校验与运行期入队共用同一规则。
	 * @param url 回调地址，可为 null
	 * @return 以 http: 或 https: 开头（忽略大小写）时返回 true，null 或其他协议返回 false
	 */
	public static boolean isCallbackUrl(String url) {
		return HttpUtil.isHttp(url) || HttpUtil.isHttps(url);
	}

	/**
	 * 判断是否为有效节点
	 * <p>
	 * 有效节点的条件： 1. 节点对象不为null 2. 节点ID不为空
	 * </p>
	 * @param childNode 要判断的节点对象
	 * @return true=有效节点，false=无效节点
	 */
	public static boolean isNode(Node childNode) {
		return childNode != null && StrUtil.isNotBlank(childNode.getId());
	}

	/**
	 * 为流程添加结束节点
	 * <p>
	 * 递归遍历流程节点链，找到最末端节点并添加结束节点。 Flowable引擎要求流程必须有明确的结束节点。
	 * </p>
	 * @param node 流程起始节点
	 */
	public static void addEndNode(Node node) {

		Node children = node.getChildren();
		if (isNode(children)) {
			addEndNode(children);
		}
		else {
			Node end = new Node();
			end.setId("end");
			end.setType(NodeTypeEnum.END.getValue());
			end.setName("结束节点");
			end.setParentId(node.getId());
			node.setChildren(end);
		}

	}

	/**
	 * 查找需要发起人选择执行人的节点
	 * <p>
	 * 递归遍历流程节点，找出所有设置为"发起人自选"类型的审批节点。 这些节点在流程发起时需要发起人手动指定执行人。 支持处理条件分支和并行分支中的节点。
	 * </p>
	 * @param node 要遍历的起始节点
	 * @return 需要发起人选择执行人的节点ID列表
	 */
	public static List<String> selectUserNodeId(Node node) {
		List<String> list = new ArrayList<>();

		if (!isNode(node)) {
			return list;
		}

		Integer type = node.getType();

		if (type == NodeTypeEnum.APPROVAL.getValue().intValue()) {

			Integer assignedType = node.getAssignedType();

			boolean selfSelect = assignedType == ProcessInstanceConstant.AssignedTypeClass.SELF_SELECT;
			if (selfSelect) {
				list.add(node.getId());
			}
		}

		if (type == NodeTypeEnum.EXCLUSIVE_GATEWAY.getValue().intValue()
				|| type == NodeTypeEnum.PARALLEL_GATEWAY.getValue().intValue()) {

			// 条件分支
			List<Node> branchs = node.getConditionNodes();
			for (Node branch : branchs) {
				Node children = branch.getChildren();
				List<String> strings = selectUserNodeId(children);
				list.addAll(strings);
			}
		}

		List<String> next = selectUserNodeId(node.getChildren());
		list.addAll(next);
		return list;
	}

}
