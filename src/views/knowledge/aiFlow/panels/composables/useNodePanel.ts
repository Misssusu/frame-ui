import { i18n } from '/@/i18n';
import { ref, computed, inject, watch, type Ref, provide, type InjectionKey, type ComputedRef } from 'vue';
import type { Node, ParamItem } from '../../types/node';
import type { PreviousNodeOutput } from '../../types/panel';
import { getUpstreamNodes } from '../../utils/workflowGraph';
import { validateNode } from '../../utils/nodeValidation';
import { flowDesignerContextKey, type FlowDesignerContext } from '../../types/designer';
import { expandNodeOutputParams } from '../../utils/variableAggregator';

import { getInputSourceError } from '../../utils/validate';
import { appendTemplateInputs, bindTemplateSource, getTemplateInputState } from '../../utils/template-inputs';

export const templateInputStateKey: InjectionKey<ComputedRef<ReturnType<typeof getTemplateInputState>>> = Symbol('templateInputState');

export const inputSourceErrorsKey: InjectionKey<ComputedRef<Record<string, string | undefined>>> = Symbol('inputSourceErrors');

export interface ValidationResult {
	valid: boolean;
	errors: { field: string; message: string }[];
}

function buildLoopVariableParams(loopVarName: string): ParamItem[] {
	const params: ParamItem[] = [];
	const addLoopParam = (name: string, description: string) => {
		if (!params.some((param) => param.name === name)) {
			params.push({ name, type: 'Number', description });
		}
	};
	addLoopParam('total', i18n.global.t('aiFlowMessages.totalIterations'));
	if (loopVarName && loopVarName !== 'total') {
		addLoopParam(loopVarName, i18n.global.t('aiFlowMessages.currentIterationIndexStartsAt0'));
	}
	addLoopParam('index', i18n.global.t('aiFlowMessages.currentIterationIndexStartsAt0'));
	return params;
}

export function useNodePanel(node: Ref<Node>) {
	const parent = inject(flowDesignerContextKey, null) || inject<FlowDesignerContext | null>('parent', null);
	const childNodeParent = inject<any>('childNodeParent', null);
	const actualParent = computed(() => childNodeParent ?? parent);

	const inputParams = ref<ParamItem[]>(node.value.inputParams || []);
	const outputParams = ref<ParamItem[]>(node.value.outputParams || []);
	const templateInputState = computed(() => getTemplateInputState({ ...node.value, inputParams: inputParams.value }));
	provide(templateInputStateKey, templateInputState);
	const inputSourceErrors = computed(() =>
		Object.fromEntries(
			templateInputState.value.names.map((name) => [
				name,
				getInputSourceError({ ...node.value, inputParams: inputParams.value }, name, actualParent.value?.nodes || [], {
					connections: actualParent.value?.connections || [],
					env: actualParent.value?.env || [],
					loopNode: childNodeParent?.loopNode,
				}),
			])
		)
	);
	provide(inputSourceErrorsKey, inputSourceErrors);

	const previousNodes = computed<Node[]>(() => {
		const startNodeId = childNodeParent?.loopNode?.id || node.value.id;
		return getUpstreamNodes(actualParent.value?.nodes || [], actualParent.value?.connections || [], startNodeId);
	});

	const previousInputParams = computed(() => {
		return previousNodes.value.map((n) => ({
			id: n.id,
			name: n.name || n.id,
			list: n.inputParams || [],
		}));
	});

	const previousOutputParams = computed<PreviousNodeOutput[]>(() => {
		const nodeOutputs: PreviousNodeOutput[] = previousNodes.value.map((n) => ({
			id: n.id,
			name: n.name || n.id,
			list: expandNodeOutputParams(n),
		}));

		if (actualParent.value?.env?.length) {
			nodeOutputs.push({
				id: 'global',
				name: i18n.global.t('aiFlowMessages.globalEnvironmentVariables'),
				list: actualParent.value.env.map((env: { name: string; value: any }) => ({
					name: env.name,
					value: 'global',
				})),
			});
		}

		if (childNodeParent?.loopNode) {
			const loopVarName = childNodeParent.loopVarName || 'index';
			nodeOutputs.push({
				id: 'loop',
				name: i18n.global.t('aiFlowMessages.loopVariables'),
				list: buildLoopVariableParams(loopVarName),
			});
		}

		return nodeOutputs;
	});

	const nextNode = computed<Node>(() => {
		const connection = actualParent.value?.connections?.find((conn: { sourceId: string }) => conn.sourceId === node.value.id);
		if (!connection) return {} as Node;
		return actualParent.value?.nodes?.find((n: Node) => n.id === connection.targetId) || ({} as Node);
	});

	function addParam() {
		let index = inputParams.value.length + 1;
		while (inputParams.value.some((param) => param.name === `arg${index}`)) index++;
		inputParams.value.push({ name: `arg${index}`, type: '' });
	}

	function addOutput() {
		outputParams.value.push({ name: `result${outputParams.value.length + 1}`, type: '' });
	}

	function removeParam(index: number) {
		inputParams.value.splice(index, 1);
	}

	function removeOutput(index: number) {
		outputParams.value.splice(index, 1);
	}

	/** 插入变量时绑定上游来源，返回模板中应使用的变量名。 */
	function bindInputSource(source: string, outputName: string): string {
		const { name, inputParams: next } = bindTemplateSource(inputParams.value, source, outputName);
		if (next !== inputParams.value) inputParams.value = next;
		return name;
	}

	function updateVariables() {
		node.value.outputParams = [...outputParams.value];
		node.value.inputParams = [...inputParams.value];
	}

	function validate(): ValidationResult {
		return validateNode(node.value, actualParent.value?.nodes || [], {
			currentFlowId: parent?.id,
			connections: actualParent.value?.connections || [],
			env: actualParent.value?.env || [],
			loopNode: childNodeParent?.loopNode,
		});
	}

	function updateValidationStatus() {
		// 即时状态与保存/发布共用唯一校验注册表，避免面板规则漂移。
		const r = validate();
		const target = node.value as Node & { hasValidationError?: boolean; validationErrors?: ValidationResult['errors'] };
		const nextErrors = r.errors || [];
		const errorsChanged =
			target.validationErrors?.length !== nextErrors.length ||
			nextErrors.some((item, index) => {
				const current = target.validationErrors?.[index];
				return current?.field !== item.field || current?.message !== item.message;
			});

		if (target.hasValidationError !== !r.valid) {
			target.hasValidationError = !r.valid;
		}
		if (errorsChanged) {
			target.validationErrors = nextErrors;
		}
		return r;
	}

	watch(outputParams, () => updateVariables(), { deep: true });
	watch(inputParams, () => updateVariables(), { deep: true });
	watch(
		() => templateInputState.value.names,
		() => {
			const next = appendTemplateInputs({ ...node.value, inputParams: inputParams.value });
			if (next !== inputParams.value) inputParams.value = next;
		},
		{ immediate: true }
	);
	watch(node, () => updateValidationStatus(), { deep: true, flush: 'post' });

	return {
		parent: actualParent,
		inputParams,
		templateInputState,
		inputSourceErrors,
		outputParams,
		previousNodes,
		previousInputParams,
		previousOutputParams,
		nextNode,
		addParam,
		bindInputSource,
		addOutput,
		removeParam,
		removeOutput,
		updateVariables,
		validate,
		updateValidationStatus,
	};
}
