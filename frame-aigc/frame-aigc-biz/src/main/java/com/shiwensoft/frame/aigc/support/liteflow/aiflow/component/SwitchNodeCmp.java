package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import cn.hutool.script.JavaScriptEngine;
import cn.hutool.script.ScriptUtil;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.NodeTypeConstants;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiSwitchNode;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.extern.slf4j.Slf4j;
import org.openjdk.nashorn.api.scripting.ScriptObjectMirror;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Switch 节点组件。
 * <p>
 * 负责执行 Switch 节点的 JavaScript 逻辑，解析返回的单值或数组结果，
 * 计算本次命中的全部 case，并将结果写入执行上下文，供后续分支守卫节点判断是否放行。
 *
 * @author frame
 * @date 2026/04/20
 */
@Slf4j
@LiteflowComponent(AiFlowNodeConstants.SWITCH)
public class SwitchNodeCmp extends AbstractAiFlowNodeComponent {

	/**
	 * JavaScript 引擎。
	 */
	private static final JavaScriptEngine JS_ENGINE = ScriptUtil.getJavaScriptEngine();

	/**
	 * 校验 Switch 节点参数。
	 *
	 * @param node 节点定义
	 * @param ctx  流程上下文
	 */
	@Override
	protected void validateParams(AiNodeDefinition node, AiFlowContext ctx) {
		AiSwitchNode config = node.getSwitchParams();
		if (config == null || CollUtil.isEmpty(config.getCases())) {
			throw FlowException.invalidParam("分支节点配置无效");
		}
		if (StrUtil.isBlank(config.getCode())) {
			throw FlowException.invalidParam("分支判断代码不能为空");
		}
		for (AiSwitchNode.Case caseItem : config.getCases()) {
			if (caseItem == null || StrUtil.isBlank(caseItem.getValue())) {
				throw FlowException.invalidParam("分支值不能为空");
			}
		}
	}

	/**
	 * 执行 Switch 节点逻辑。
	 *
	 * @param node 节点定义
	 * @param ctx  流程上下文
	 * @return 执行结果
	 * @throws Exception 执行异常
	 */
	@Override
	protected Dict doProcess(AiNodeDefinition node, AiFlowContext ctx) throws Exception {
		AiSwitchNode config = node.getSwitchParams();
		Dict variables = getInputVariables(node, ctx);
		Object rawResult = executeCondition(config, variables);
		List<String> normalizedResults = normalizeResults(rawResult);
		List<Integer> matchedIndexes = findMatchingCaseIndexes(config.getCases(), normalizedResults);
		if (matchedIndexes.isEmpty() && !hasVariableAggregator(node.getId(), ctx)) {
			throw FlowException.invalidParam(normalizedResults.isEmpty() ? "分支条件执行结果为空" : "分支条件未命中任何分支");
		}
		List<String> matchedValues = matchedIndexes.stream()
				.map(index -> config.getCases().get(index).getValue())
				.toList();
		Integer firstIndex = matchedIndexes.isEmpty() ? null : matchedIndexes.get(0);
		String firstValue = matchedValues.isEmpty() ? null : matchedValues.get(0);

		ctx.recordBranchSelections(node.getId(), matchedIndexes);
		node.setBranchIndex(firstIndex);

		return Dict.create()
				.set(FlowConstant.INDEX, firstIndex)
				.set(FlowConstant.RESULT, firstValue)
				.set(FlowConstant.INDEXES, matchedIndexes)
				.set(FlowConstant.RESULTS, matchedValues)
				.set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
	}

	/**
	 * 判断当前 Switch 是否显式绑定变量聚合节点。
	 */
	private boolean hasVariableAggregator(String sourceNodeId, AiFlowContext ctx) {
		return ctx.getNodeDefinitionMap().values().stream()
				.filter(candidate -> NodeTypeConstants.VARIABLE_AGGREGATOR.equalsIgnoreCase(candidate.getType()))
				.map(AiNodeDefinition::getVariableAggregatorParams)
				.anyMatch(params -> params != null && StrUtil.equals(sourceNodeId, params.getSourceNodeId()));
	}

	/**
	 * 执行 JavaScript 条件逻辑。
	 *
	 * @param config    Switch 配置
	 * @param variables 输入变量
	 * @return 原始执行结果
	 * @throws Exception 执行异常
	 */
	Object executeCondition(AiSwitchNode config, Dict variables) throws Exception {
		String code = FreeMarkerKit.render(config.getCode(), variables);
		JS_ENGINE.eval(code);
		return JS_ENGINE.invokeFunction("main", variables);
	}

	/**
	 * 归一化 Switch 返回值。
	 *
	 * @param rawResult 原始结果
	 * @return 归一化后的字符串列表
	 * @throws FlowException 结果不合法时抛出异常
	 */
	static List<String> normalizeResults(Object rawResult) throws FlowException {
		if (rawResult == null) {
			return List.of();
		}

		List<String> results = new ArrayList<>();
		if (rawResult instanceof CharSequence || rawResult instanceof Number || rawResult instanceof Boolean) {
			results.add(normalizeSingleResult(rawResult));
		}
		else if (rawResult instanceof List<?> listResult) {
			for (Object item : listResult) {
				results.add(normalizeSingleResult(item));
			}
		}
		else if (rawResult instanceof ScriptObjectMirror scriptObjectMirror && scriptObjectMirror.isArray()) {
			for (Object item : scriptObjectMirror.values()) {
				results.add(normalizeSingleResult(item));
			}
		}
		else if (rawResult.getClass().isArray()) {
			int length = Array.getLength(rawResult);
			for (int index = 0; index < length; index++) {
				results.add(normalizeSingleResult(Array.get(rawResult, index)));
			}
		}
		else {
			throw FlowException.invalidParam("分支条件执行结果类型不支持，只支持单值或数组");
		}

		return results;
	}

	/**
	 * 归一化单个结果值。
	 *
	 * @param rawValue 原始值
	 * @return 字符串结果
	 * @throws FlowException 值为空时抛出异常
	 */
	private static String normalizeSingleResult(Object rawValue) throws FlowException {
		if (rawValue == null) {
			throw FlowException.invalidParam("分支条件执行结果为空");
		}
		String value = String.valueOf(rawValue).trim();
		if (StrUtil.isBlank(value)) {
			throw FlowException.invalidParam("分支条件执行结果为空");
		}
		return value;
	}

	/**
	 * 查找命中的分支索引列表。
	 *
	 * @param cases   分支配置
	 * @param results 归一化结果
	 * @return 命中的分支索引
	 * @throws FlowException 分支配置为空时抛出异常
	 */
	static List<Integer> findMatchingCaseIndexes(List<AiSwitchNode.Case> cases, Collection<String> results) throws FlowException {
		if (CollUtil.isEmpty(cases)) {
			throw FlowException.invalidParam("分支条件列表为空");
		}
		if (CollUtil.isEmpty(results)) {
			return List.of();
		}

		Set<Integer> matchedIndexes = new LinkedHashSet<>();
		for (String result : results) {
			for (int index = 0; index < cases.size(); index++) {
				AiSwitchNode.Case caseItem = cases.get(index);
				if (StrUtil.equalsIgnoreCase(result, caseItem.getValue())) {
					matchedIndexes.add(index);
				}
			}
		}

		return new ArrayList<>(matchedIndexes);
	}

}
