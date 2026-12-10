import { i18n } from '/@/i18n';
import { isBlankText, trimText } from '/@/utils/validate';
import { NODE_TYPE_NAMES, type Connection, type Node, type NodeTypeName } from '../types/node';
import { type TemplateValidationContext, getInputSourceError, validateEndTemplate, validatejson, validateNodeTemplates } from './validate';
import { validateVariableAggregatorTopology } from './variableAggregator';

export const NODE_VALIDATION_TYPES = NODE_TYPE_NAMES;

export type NodeValidationType = NodeTypeName;

export interface NodeValidationError {
	field: string;
	message: string;
	nodeId?: string;
}

export interface NodeValidationResult {
	valid: boolean;
	errors: NodeValidationError[];
}

export interface NodeValidationContext extends TemplateValidationContext {
	currentFlowId?: string | number | null;
	connections?: Connection[];
}

type NodeValidator = (node: Node, allNodes: Node[], context: NodeValidationContext) => NodeValidationError[];

const LOOP_UNSUPPORTED_CHILD_NODE_TYPES = new Set(['start', 'end', 'loop', 'switch', 'question', 'variableaggregator']);
const loopChildTypeError = () =>
	i18n.global.t('aiFlowMessages.selectABusinessNodeStartEndBranchClassificationAggregationAndLoopNodesAreNotSupported');

function error(field: string, message: string): NodeValidationError {
	return { field, message };
}

function hasValue(value: unknown): boolean {
	return value !== null && value !== undefined && value !== '';
}

function validateNamedInput(node: Node, name: string, allNodes: Node[], context: NodeValidationContext): NodeValidationError[] {
	const input = (node.inputParams || []).find((param) => param.name === name);
	if (!input) {
		return [error(name, i18n.global.t('aiFlowMessages.keepTheValueVariableInput', [name]))];
	}
	if (isBlankText(input.type)) {
		return [error(name, i18n.global.t('aiFlowMessages.selectTheParameterInputForValue', [name]))];
	}
	const sourceError = getInputSourceError(node, name, allNodes, context);
	return sourceError ? [error(name, sourceError)] : [];
}

function isImageInputMapping(node: Node, allNodes: Node[], inputName: string, context: NodeValidationContext): boolean {
	if (getInputSourceError(node, inputName, allNodes, context)) return false;
	const mapping = (node.inputParams || []).find((param) => param.name === inputName);
	const sourcePath = typeof mapping?.type === 'string' ? mapping.type : '';
	const separator = sourcePath.indexOf('.');
	if (separator <= 0 || separator === sourcePath.length - 1) return false;

	const sourceNodeId = sourcePath.slice(0, separator);
	const outputName = sourcePath.slice(separator + 1);
	const sourceNode = allNodes.find((item) => item.id === sourceNodeId);
	return Boolean(sourceNode?.outputParams?.some((param) => param.name === outputName && param.inputType === 'image'));
}

const validators: Record<NodeValidationType, NodeValidator> = {
	start(node) {
		const errors: NodeValidationError[] = [];
		const inputParams = node.inputParams || [];
		if (inputParams.some((param) => isBlankText(param.name) || isBlankText(param.type))) {
			errors.push(error('inputParams', i18n.global.t('aiFlowMessages.completeAllVariableDefinitions')));
		}
		inputParams.forEach((param, index) => {
			if (!/^[a-zA-Z][a-zA-Z0-9_]*$/.test(param.type || ''))
				errors.push(
					error(
						`inputParams.${index}.type`,
						i18n.global.t('aiFlowMessages.variableNamesMustStartWithALetterAndContainOnlyLettersNumbersAndUnderscores')
					)
				);
			const name = trimText(param.name);
			if (name.length < 2 || name.length > 20)
				errors.push(error(`inputParams.${index}.name`, i18n.global.t('aiFlowMessages.displayNamesMustHave2To20Characters')));
		});
		if (!inputParams.some((param) => param.inputType === 'input')) {
			errors.push(error('inputParams', i18n.global.t('aiFlowMessages.theVariableListMustIncludeAnInputField')));
		}
		return errors;
	},
	end(node, allNodes, context) {
		return validateEndTemplate(node, allNodes, context);
	},
	switch(node) {
		const errors: NodeValidationError[] = [];
		const cases = node.switchParams?.cases || [];
		if (!cases.length) {
			errors.push(error('cases', i18n.global.t('aiFlowMessages.addAtLeastOneBranchCondition')));
		}
		if (isBlankText(node.switchParams?.code)) {
			errors.push(error('code', i18n.global.t('aiFlowMessages.enterTheBranchConditionCode')));
		}

		const seenValues = new Set<string>();
		cases.forEach((item: { name?: string; value?: string | number }, index: number) => {
			if (isBlankText(item.name)) {
				errors.push(error(`cases.${index}.name`, i18n.global.t('aiFlowMessages.enterTheNameOfBranchValue', [index + 1])));
			}
			const caseValue = item.value === null || item.value === undefined ? '' : String(item.value).trim();
			if (!caseValue) {
				errors.push(error(`cases.${index}.value`, i18n.global.t('aiFlowMessages.enterTheValueOfBranchValue', [index + 1])));
				return;
			}
			if (seenValues.has(caseValue)) {
				errors.push(error(`cases.${index}.value`, i18n.global.t('aiFlowMessages.branchValueValueMustBeUnique', [caseValue])));
				return;
			}
			seenValues.add(caseValue);
		});
		return errors;
	},
	variableAggregator(node, allNodes, context) {
		return validateVariableAggregatorTopology(node, allNodes, context.connections || []).map((item) => error(item.field, item.message));
	},
	loop(node, allNodes, context) {
		const errors: NodeValidationError[] = [];
		const childNodes: Node[] = node.loopParams?.childNodes || [];
		if (
			!Number.isInteger(node.loopParams?.maxIterations) ||
			!node.loopParams?.maxIterations ||
			node.loopParams.maxIterations < 1 ||
			node.loopParams.maxIterations > 10
		) {
			errors.push(error('maxIterations', i18n.global.t('aiFlowMessages.theMaximumIterationCountMustBeAnIntegerFrom1To10')));
		}
		if (!childNodes.length) {
			errors.push(error('childNodes', i18n.global.t('aiFlowMessages.selectOneLoopBodyNode')));
		}
		if (childNodes.length > 1) {
			errors.push(error('childNodes', i18n.global.t('aiFlowMessages.aLoopSupportsOnlyOneBodyNodeRemoveExtraNodes')));
		}

		childNodes.forEach((childNode, index) => {
			const childType = typeof childNode?.type === 'string' ? childNode.type.toLowerCase() : '';
			if (!childType || LOOP_UNSUPPORTED_CHILD_NODE_TYPES.has(childType)) {
				errors.push(error(`childNodes.${index}`, loopChildTypeError()));
				return;
			}
			const childResult = validateNode(childNode, [...allNodes, ...childNodes], { ...context, loopNode: node });
			const childName = childNode.name || i18n.global.t('aiFlowMessages.valueNode', [childNode.type]);
			childResult.errors.forEach((childError) => {
				errors.push(
					error(
						`loopParams.childNodes[${index}].${childError.field}`,
						i18n.global.t('aiFlowMessages.loopBodyNodeValueValue', [childName, childError.message])
					)
				);
			});
		});
		return errors;
	},
	llm(node, allNodes, context) {
		const errors: NodeValidationError[] = [];
		if (!hasValue(node.llmParams?.modelConfig?.model)) {
			errors.push(error('model', i18n.global.t('aiFlowMessages.selectALanguageModel')));
		}
		const modelConfig = node.llmParams?.modelConfig;
		const isVision = modelConfig?.isVision === '1' || modelConfig?.isVision === true;
		if (isVision) {
			const mediaInput = typeof modelConfig?.mediaInput === 'string' ? modelConfig.mediaInput : '';
			if (isBlankText(mediaInput)) {
				errors.push(error('mediaInput', i18n.global.t('aiFlowMessages.selectAMultimodalInputVariable')));
			} else if (!isImageInputMapping(node, allNodes, mediaInput, context)) {
				errors.push(error('mediaInput', i18n.global.t('aiFlowMessages.multimodalInputMustUseAnImagePdfVariable')));
			}
		}
		const messages = node.llmParams?.messages || [];
		if (!messages.some((message: { content?: string }) => !isBlankText(message.content))) {
			errors.push(error('messages', i18n.global.t('aiFlowMessages.enterAtLeastOneChatMessage')));
		}
		return errors;
	},
	question(node, allNodes, context) {
		const errors = validateNamedInput(node, 'question', allNodes, context);
		if (!hasValue(node.questionParams?.modelConfig?.model)) {
			errors.push(error('model', i18n.global.t('aiFlowMessages.selectARoutingModel')));
		}
		const categories = node.questionParams?.categories || [];
		const values = categories.map((category) => trimText(category.value));
		if (new Set(values).size !== values.length) errors.push(error('categories', i18n.global.t('aiFlowMessages.categoryTopicsMustBeUnique')));
		const config = node.questionParams?.modelConfig;
		for (const [field, max] of [
			['temperature', 2],
			['top_p', 1],
		] as const) {
			const value = config?.[field];
			if (value !== undefined && (!Number.isFinite(value) || value < 0 || value > max))
				errors.push(error(field, i18n.global.t('aiFlowMessages.valueMustBeANumberFrom0ToValue', [field, max])));
		}
		if (!categories.length) {
			errors.push(error('categories', i18n.global.t('aiFlowMessages.addAtLeastOneQuestionCategory')));
		} else if (categories.some((category: { value?: string }) => isBlankText(category.value))) {
			errors.push(error('categories', i18n.global.t('aiFlowMessages.enterTheTopicForEveryCategory')));
		}
		return errors;
	},
	structured(node) {
		const errors: NodeValidationError[] = [];
		if (!hasValue(node.structuredParams?.modelConfig?.model)) {
			errors.push(error('model', i18n.global.t('aiFlowMessages.selectALanguageModel')));
		}
		if (!node.structuredParams?.jsonFields?.length) {
			errors.push(error('jsonFields', i18n.global.t('aiFlowMessages.defineAtLeastOneOutputField')));
		}
		return errors;
	},
	rag(node) {
		return (
			node.ragParams?.datasetIds != null
				? node.ragParams.datasetIds.length > 0 && node.ragParams.datasetIds.every(hasValue)
				: hasValue(node.ragParams?.datasetId)
		)
			? []
			: [error('datasetId', i18n.global.t('aiFlowMessages.selectAKnowledgeBase'))];
	},
	mcp(node) {
		return hasValue(node.mcpParams?.mcpId) ? [] : [error('mcpId', i18n.global.t('aiFlowMessages.selectAnMcpService'))];
	},
	aiData(node, allNodes, context) {
		const errors = validateNamedInput(node, 'question', allNodes, context);
		if (!hasValue(node.aiDataParams?.dataId)) {
			errors.push(error('dataId', i18n.global.t('aiFlowMessages.selectAQueryDataset')));
		}
		if (!hasValue(node.aiDataParams?.model)) {
			errors.push(error('model', i18n.global.t('aiFlowMessages.selectALanguageModel')));
		}
		if (isBlankText(node.aiDataParams?.prompt)) {
			errors.push(error('prompt', i18n.global.t('aiFlowMessages.enterTheQuestionTemplate')));
		}
		return errors;
	},
	report(node) {
		const errors: NodeValidationError[] = [];
		if (!hasValue(node.reportParams?.reportId)) {
			errors.push(error('reportId', i18n.global.t('aiFlowMessages.selectAReportTemplate')));
		}
		if (!hasValue(node.reportParams?.model)) {
			errors.push(error('model', i18n.global.t('aiFlowMessages.selectALanguageModel')));
		}
		if (isBlankText(node.reportParams?.prompt)) {
			errors.push(error('prompt', i18n.global.t('aiFlowMessages.theReportNodeInputMessageIsRequired')));
		}
		return errors;
	},
	skills(node) {
		// 后端 SkillsNodeCmp 要求输入消息非空，前端提前拦截
		return isBlankText(node.skillsParams?.prompt) ? [error('prompt', i18n.global.t('aiFlowMessages.theSkillsNodeInputMessageIsRequired'))] : [];
	},
	subFlow(node, _allNodes, context) {
		const errors: NodeValidationError[] = [];
		if (!hasValue(node.subFlowParams?.flowId)) {
			errors.push(error('flowId', i18n.global.t('aiFlowMessages.selectATargetSubflow')));
		}
		if (
			hasValue(node.subFlowParams?.flowId) &&
			hasValue(context.currentFlowId) &&
			String(node.subFlowParams?.flowId) === String(context.currentFlowId)
		) {
			errors.push(error('flowId', i18n.global.t('aiFlowMessages.aSubflowCannotCallItself')));
		}
		if (
			(node.subFlowParams?.paramMappings || []).some((item: { name?: string; type?: string }) => isBlankText(item.name) || isBlankText(item.type))
		) {
			errors.push(error('paramMappings', i18n.global.t('aiFlowMessages.completeTheSubflowParameterMappings')));
		}
		return errors;
	},
	ocr(node, allNodes, context) {
		const errors = validateNamedInput(node, 'imageUrl', allNodes, context);
		if (!hasValue(node.ocrParams?.ocrId)) {
			errors.push(error('ocrId', i18n.global.t('aiFlowMessages.selectAnOcrTemplate')));
		}
		return errors;
	},
	documentParser(node, allNodes, context) {
		return validateNamedInput(node, 'fileUrl', allNodes, context);
	},
	imageGen(node) {
		const errors: NodeValidationError[] = [];
		if (!hasValue(node.imageGenParams?.model)) {
			errors.push(error('model', i18n.global.t('aiFlowMessages.selectAnImageGenerationModel')));
		}
		const promptParam = (node.inputParams || []).find((param) => param.name === 'prompt');
		if (isBlankText(promptParam?.type) && isBlankText(node.imageGenParams?.prompt)) {
			errors.push(error('prompt', i18n.global.t('aiFlowMessages.selectAPromptSourceOrEnterAPositivePrompt')));
		}
		return errors;
	},
	voiceGen(node, allNodes, context) {
		const errors = validateNamedInput(node, 'input', allNodes, context);
		if (!hasValue(node.voiceGenParams?.model)) {
			errors.push(error('model', i18n.global.t('aiFlowMessages.selectASpeechSynthesisModel')));
		}
		return errors;
	},
	code(node) {
		return !isBlankText(node.codeParams?.code) ? [] : [error('code', i18n.global.t('aiFlowMessages.enterTheCodeToRun'))];
	},
	text(node) {
		return !isBlankText(node.textParams?.content) ? [] : [error('content', i18n.global.t('aiFlowMessages.enterTheTextContent'))];
	},
	db(node) {
		const errors: NodeValidationError[] = [];
		if (isBlankText(node.dbParams?.dbId)) {
			errors.push(error('dbId', i18n.global.t('aiFlowMessages.selectADataSource')));
		}
		if (isBlankText(node.dbParams?.sql)) {
			errors.push(error('sql', i18n.global.t('aiFlowMessages.enterTheSqlStatement')));
		}
		return errors;
	},
	http(node) {
		const errors: NodeValidationError[] = [];
		if (isBlankText(node.httpParams?.url)) {
			errors.push(error('url', i18n.global.t('aiFlowMessages.enterTheRequestUrl')));
		}
		if (!hasValue(node.httpParams?.method)) {
			errors.push(error('method', i18n.global.t('aiFlowMessages.selectARequestMethod')));
		}
		if (node.httpParams?.contentType === 'application/json' && node.httpParams?.jsonBody && !validatejson(node.httpParams.jsonBody)) {
			errors.push(error('jsonBody', i18n.global.t('aiFlowMessages.invalidJsonBody')));
		}
		return errors;
	},
	notice(node) {
		const errors: NodeValidationError[] = [];
		if (!hasValue(node.noticeParams?.channelId)) {
			errors.push(error('channelId', i18n.global.t('aiFlowMessages.selectAChannel')));
		}
		if (!hasValue(node.noticeParams?.templateId)) {
			errors.push(error('templateId', i18n.global.t('aiFlowMessages.selectATemplate')));
		}
		return errors;
	},
	dify(node) {
		const errors: NodeValidationError[] = [];
		const timeout = node.difyParams?.timeoutSeconds;
		if (timeout !== undefined && (!Number.isInteger(timeout) || timeout < 10 || timeout > 300))
			errors.push(error('timeoutSeconds', i18n.global.t('aiFlowMessages.theTimeoutMustBeAnIntegerFrom10To300Seconds')));
		if (isBlankText(node.difyParams?.baseUrl)) {
			errors.push(error('baseUrl', i18n.global.t('aiFlowMessages.enterTheDifyServiceUrl')));
		}
		if (isBlankText(node.difyParams?.apiKey)) {
			errors.push(error('apiKey', i18n.global.t('aiFlowMessages.enterTheDifyApiKey')));
		}
		if (isBlankText(node.difyParams?.userId)) {
			errors.push(error('userId', i18n.global.t('aiFlowMessages.selectADifyUserIdVariable')));
		}
		const inputs = node.difyParams?.inputs || [];
		if (!inputs.length) {
			errors.push(error('difyInputs', i18n.global.t('aiFlowMessages.addAtLeastOneWorkflowInputParameter')));
		} else if (inputs.some((input: { key?: string; value?: string }) => isBlankText(input.key) || isBlankText(input.value))) {
			errors.push(error('difyInputs', i18n.global.t('aiFlowMessages.completeAllWorkflowInputParameters')));
		}
		if (
			(node.difyParams?.fileMappings || []).some(
				(fileMapping: { key?: string; value?: string; type?: string }) =>
					isBlankText(fileMapping.key) || isBlankText(fileMapping.value) || isBlankText(fileMapping.type)
			)
		) {
			errors.push(error('fileMappings', i18n.global.t('aiFlowMessages.completeAllFileMappings')));
		}
		return errors;
	},
	coze(node) {
		const errors: NodeValidationError[] = [];
		const timeout = node.cozeParams?.timeoutSeconds;
		if (timeout !== undefined && (!Number.isInteger(timeout) || timeout < 10 || timeout > 300))
			errors.push(error('timeoutSeconds', i18n.global.t('aiFlowMessages.theTimeoutMustBeAnIntegerFrom10To300Seconds')));
		if (isBlankText(node.cozeParams?.baseUrl)) {
			errors.push(error('baseUrl', i18n.global.t('aiFlowMessages.selectACozeServiceUrl')));
		}
		if (isBlankText(node.cozeParams?.apiKey)) {
			errors.push(error('apiKey', i18n.global.t('aiFlowMessages.enterTheCozeApiKey')));
		}
		if (isBlankText(node.cozeParams?.botId)) {
			errors.push(error('botId', i18n.global.t('aiFlowMessages.enterTheBotId')));
		}
		const inputs = node.cozeParams?.inputs || [];
		if (!inputs.length) {
			errors.push(error('cozeInputs', i18n.global.t('aiFlowMessages.addAtLeastOneChatInputParameter')));
		} else if (inputs.some((input: { key?: string; value?: string }) => isBlankText(input.key) || isBlankText(input.value))) {
			errors.push(error('cozeInputs', i18n.global.t('aiFlowMessages.completeAllChatInputParameters')));
		}
		return errors;
	},
};

export function validateNode(node: Node, allNodes: Node[] = [], context: NodeValidationContext = {}): NodeValidationResult {
	const validator = validators[node.type as NodeValidationType];
	if (!validator) {
		return {
			valid: false,
			errors: [
				{
					field: 'type',
					message: i18n.global.t('aiFlowMessages.unsupportedNodeTypeValue', [node.type || i18n.global.t('aiFlowMessages.notSpecified')]),
					nodeId: node.id,
				},
			],
		};
	}

	const errors = validator(node, allNodes, context);
	if (node.type !== 'end') {
		errors.push(...validateNodeTemplates(node, allNodes, context));
	}

	const normalizedErrors = errors.map((item) => ({ ...item, nodeId: node.id }));
	return {
		valid: normalizedErrors.length === 0,
		errors: normalizedErrors,
	};
}
