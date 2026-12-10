import { i18n } from '/@/i18n';
import { generateUUID } from '/@/utils/other';
import { list as listModels } from '/@/api/knowledge/aiModel';
import { AiModelType } from '/@/utils/aiModel';
import { getNodeConfig } from '../nodes/nodeTypes';
import type { Connection, LlmParams, Node, ParamItem } from '../types/node';

/** 开始节点输入变量映射为输出参数，下游通过 `${startId}.${变量名}` 引用；与 StartPanel 的同步规则一致。 */
export function mapStartOutputParams(inputParams: ParamItem[]): ParamItem[] {
	return inputParams.map((param) => ({
		name: param.type ?? '',
		type: param.type ?? '',
		value: '',
		required: Boolean(param.required),
		inputType: param.inputType ?? 'input',
		options: [...(param.options ?? [])],
	}));
}

/** 新流程默认带一个"用户问题"输入框，避免一打开就校验失败。 */
export function createDefaultStartNode(x = 300, y = 200): Node {
	const startNode = getNodeConfig('start') as unknown as Node;
	startNode.id = `node_${generateUUID()}`;
	startNode.x = x;
	startNode.y = y;
	startNode.inputParams = [
		{
			name: i18n.global.t('aiFlowMessages.defaultQuestionDisplayName'),
			type: 'question',
			value: '',
			required: true,
			inputType: 'input',
			options: [],
			disabled: false,
		},
	];
	startNode.outputParams = mapStartOutputParams(startNode.inputParams);
	return startNode;
}

let inflightModelRequest: Promise<string> | null = null;

/**
 * 当前租户第一个可用对话模型；没有模型或查询失败时返回空字符串。
 * 只合并同时发出的请求，结束后不缓存，模型列表或租户变化后下一次新增即可取到最新结果。
 */
export function fetchDefaultChatModel(): Promise<string> {
	if (!inflightModelRequest) {
		inflightModelRequest = listModels({ modelType: [AiModelType.Chat] })
			.then((res: { data?: Array<{ name?: string; provider?: string; modelName?: string }> }) => {
				const model = res?.data?.[0];
				return model ? model.name || `${model.provider}:${model.modelName}` : '';
			})
			.catch(() => '')
			.finally(() => {
				inflightModelRequest = null;
			});
	}
	return inflightModelRequest;
}

const MODEL_CONFIG_KEYS: Record<string, 'llmParams' | 'questionParams' | 'structuredParams'> = {
	llm: 'llmParams',
	question: 'questionParams',
	structured: 'structuredParams',
};

/**
 * 模型类节点没有选择模型时，自动填入默认对话模型。
 * 迟到的结果只在以下条件同时满足时写入：节点仍在画布上（isActive）、模型配置对象未被面板接管或替换、用户尚未选择模型。
 */
export async function fillDefaultModel(node: Node, isActive: () => boolean = () => true): Promise<void> {
	const key = MODEL_CONFIG_KEYS[node.type];
	if (!key) return;
	const params = (node as Record<string, any>)[key];
	const modelConfig = params?.modelConfig;
	if (!modelConfig || modelConfig.model) return;
	const model = await fetchDefaultChatModel();
	if (!model || !isActive() || params.modelConfig !== modelConfig || modelConfig.model) return;
	modelConfig.model = model;
}

/** 文本问答模板：开始 → LLM → 结束，沿用现有 DSL 协议。 */
export function buildTextQaTemplate(model: string): { nodes: Node[]; connections: Connection[] } {
	const start = createDefaultStartNode(100, 200);
	const llm = getNodeConfig('llm') as unknown as Node;
	llm.id = `node_${generateUUID()}`;
	llm.x = 450;
	llm.y = 200;
	const llmParams: LlmParams = llm.llmParams || {};
	llm.llmParams = {
		...llmParams,
		messages: [{ role: 'USER', content: '${question}' }],
		modelConfig: { ...llmParams.modelConfig, model } as NonNullable<LlmParams['modelConfig']>,
	};
	llm.inputParams = [{ name: 'question', type: `${start.id}.question` }];

	const end = getNodeConfig('end') as unknown as Node;
	end.id = `node_${generateUUID()}`;
	end.x = 800;
	end.y = 200;
	end.inputParams = [{ name: 'result', type: `${llm.id}.content`, disabled: true }];
	end.outputParams = [];

	return {
		nodes: [start, llm, end],
		connections: [
			{ sourceId: start.id, targetId: llm.id, portIndex: 0 },
			{ sourceId: llm.id, targetId: end.id, portIndex: 0 },
		],
	};
}
