import { i18n } from '/@/i18n';
import type { Node, NodeTypeName } from '../types/node';

const BRANCH_NODE_TYPES = new Set(['switch', 'question']);

export function isBranchNodeType(type?: string): boolean {
	return Boolean(type && BRANCH_NODE_TYPES.has(type));
}

interface NodeType extends Omit<Partial<Node>, 'type'> {
	type: NodeTypeName;
	name: string;
	canBeSource: boolean;
	canBeTarget: boolean;
}

// 节点分组配置
export const nodeCategories = {
	FLOW_CONTROL: {
		key: 'flow-control',
		get label() {
			return i18n.global.t('aiFlowMessages.flowControl');
		},
		order: 1,
		defaultCollapsed: false, // 默认展开状态
	},
	AI_CAPABILITY: {
		key: 'ai-capability',
		get label() {
			return i18n.global.t('aiFlowMessages.aiCapabilities');
		},
		order: 2,
		defaultCollapsed: false,
	},
	MULTIMODAL: {
		key: 'multimodal',
		get label() {
			return i18n.global.t('aiFlowMessages.multimodal');
		},
		order: 3,
		defaultCollapsed: false,
	},
	DATA_PROCESSING: {
		key: 'data-processing',
		get label() {
			return i18n.global.t('aiFlowMessages.dataProcessing');
		},
		order: 4,
		defaultCollapsed: false,
	},
	EXTERNAL_INTEGRATION: {
		key: 'external-integration',
		get label() {
			return i18n.global.t('aiFlowMessages.externalIntegrations');
		},
		order: 5,
		defaultCollapsed: false,
	},
} as const;

export const nodeTypes: NodeType[] = [
	// 流程控制
	{
		type: 'start',
		name: '开始',
		category: nodeCategories.FLOW_CONTROL.key,
		icon: 'Play',
		description: '工作流的起始节点',
		canBeSource: true,
		canBeTarget: false,
		panel: 'StartPanel',
		enablePrologue: true,
		prologue: "Hi! I'm your assistant. What can I do for you?",
	},
	{
		type: 'end',
		name: '结束',
		category: nodeCategories.FLOW_CONTROL.key,
		icon: 'CircleStop',
		description: '工作流的结束节点',
		canBeSource: false,
		canBeTarget: true,
		endParams: {
			template: '${result}',
		},
	},
	{
		type: 'switch',
		name: '分支节点',
		category: nodeCategories.FLOW_CONTROL.key,
		icon: 'GitBranch',
		description: '根据条件选择不同的执行分支',
		canBeSource: true,
		canBeTarget: true,
		switchParams: {
			code: 'function main(args) {\n  // 返回单个分支: 0\n  // return 0;\n  // 返回多个分支并行执行: [0, 1]\n  return args.arg1 === "xxx" ? [0, 1] : 1;\n}',
			cases: [
				{
					name: '分支1',
					value: 0,
				},
				{
					name: '分支2',
					value: 1,
				},
			],
		},
		outputParams: [
			{
				name: 'index',
				type: 'String',
			},
			{
				name: 'result',
				type: 'String',
			},
			{
				name: 'indexes',
				type: 'Array',
			},
			{
				name: 'results',
				type: 'Array',
			},
		],
	},
	{
		type: 'variableAggregator',
		name: '变量聚合',
		category: nodeCategories.FLOW_CONTROL.key,
		icon: 'GitMerge',
		description: '等待实际激活分支完成并汇总变量',
		canBeSource: true,
		canBeTarget: true,
		variableAggregatorParams: {
			sourceNodeId: '',
			mappings: [],
		},
		outputParams: [
			{
				name: 'result',
				type: 'Object',
			},
		],
	},
	{
		type: 'loop',
		name: '循环节点',
		category: nodeCategories.FLOW_CONTROL.key,
		icon: 'RefreshCw',
		description: '重复执行业务节点，支持迭代控制',
		canBeSource: true,
		canBeTarget: true,
		loopParams: {
			maxIterations: 10,
			childNodes: [],
			childConnections: [],
			iterationVarName: 'index',
		},
		inputParams: [],
		outputParams: [
			{
				name: 'results',
				type: 'Array',
			},
			{
				name: 'iterations',
				type: 'Number',
			},
		],
	},

	// AI能力
	{
		type: 'llm',
		name: 'LLM大模型',
		category: nodeCategories.AI_CAPABILITY.key,
		icon: 'Brain',
		description: '调用大语言模型进行对话和生成',
		canBeSource: true,
		canBeTarget: true,
		llmParams: {
			messages: [
				{
					role: 'USER',
					content: '${arg1}',
				},
			],
			modelConfig: {
				model: '',
				isVision: '0',
				max_tokens: 4096,
				temperature: 0.7,
				top_p: 1,
				frequency_penalty: 0,
				presence_penalty: 0,
				stream: true,
				mediaInput: '',
				webSearch: false,
			},
		},
		outputParams: [
			{
				name: 'content',
				type: 'String',
			},
		],
	},
	{
		type: 'question',
		name: '问题分类',
		category: nodeCategories.AI_CAPABILITY.key,
		icon: 'ListTodo',
		description: '使用AI对问题进行智能分类',
		canBeSource: true,
		canBeTarget: true,
		questionParams: {
			modelConfig: {
				model: '',
				max_tokens: 4096,
				temperature: 0.7,
				top_p: 1,
				frequency_penalty: 0,
				presence_penalty: 0,
				stream: true,
			},
			categories: [
				{
					name: '1',
					value: '1',
				},
				{
					name: '2',
					value: '2',
				},
			],
		},
		inputParams: [
			{
				name: 'question',
				type: '',
			},
		],
		outputParams: [
			{
				name: 'index',
				type: 'String',
			},
		],
	},
	{
		type: 'structured',
		name: '结构化输出',
		category: nodeCategories.AI_CAPABILITY.key,
		icon: 'Table',
		description: '将AI输出转换为结构化JSON格式',
		canBeSource: true,
		canBeTarget: true,
		structuredParams: {
			messages: [
				{
					role: 'user',
					content: '${arg1}',
				},
			],
			modelConfig: {
				model: '',
				isVision: '0',
				max_tokens: 4096,
				temperature: 0.7,
				top_p: 1,
				frequency_penalty: 0,
				presence_penalty: 0,
				stream: true,
			},
			jsonFields: [
				{
					name: 'name',
					type: 'String',
					description: '姓名',
				},
				{
					name: 'age',
					type: 'Number',
					description: '年龄',
				},
			],
		},
		inputParams: [
			{
				name: 'arg1',
				type: '',
			},
		],
		outputParams: [
			{
				name: 'result',
				type: 'Object',
			},
		],
	},
	{
		type: 'rag',
		name: 'RAG知识库',
		category: nodeCategories.AI_CAPABILITY.key,
		icon: 'BookOpen',
		description: '检索增强生成，从知识库获取相关信息',
		canBeSource: true,
		canBeTarget: true,
		ragParams: {
			datasetIds: [],
			datasetName: '',
			prompt: '${arg1}',
			onlyRecall: '1',
		},
		outputParams: [
			{
				name: 'result',
				type: 'String',
			},
			{
				name: 'ragSearched',
				type: 'String',
			},
		],
	},
	{
		type: 'mcp',
		name: 'MCP服务',
		category: nodeCategories.AI_CAPABILITY.key,
		icon: 'Puzzle',
		description: '调用模型上下文协议服务',
		canBeSource: true,
		canBeTarget: true,
		mcpParams: {
			mcpId: '',
			mcpName: '',
			prompt: '${arg1}',
		},
		outputParams: [
			{
				name: 'content',
				type: 'String',
			},
		],
	},
	{
		type: 'aiData',
		name: 'AI问数',
		category: nodeCategories.AI_CAPABILITY.key,
		icon: 'Database',
		description: '对已建模数据集进行自然语言查询并返回表格结果',
		canBeSource: true,
		canBeTarget: true,
		aiDataParams: {
			dataId: '',
			datasetName: '',
			model: '',
			prompt: '${question}',
		},
		inputParams: [
			{
				name: 'question',
				type: '',
			},
		],
		outputParams: [
			{
				name: 'content',
				type: 'String',
			},
			{
				name: 'result',
				type: 'String',
			},
		],
	},
	{
		type: 'report',
		name: 'AI报告',
		category: nodeCategories.AI_CAPABILITY.key,
		icon: 'Document',
		description: '调用AI报告模板生成Word文件并返回文件URL',
		canBeSource: true,
		canBeTarget: true,
		reportParams: {
			reportId: '',
			reportTitle: '',
			model: '',
			prompt: '${arg1}',
			polish: '1',
		},
		inputParams: [
			{
				name: 'arg1',
				type: '',
			},
		],
		outputParams: [
			{
				name: 'url',
				type: 'string',
			},
			{
				name: 'content',
				type: 'string',
			},
			{
				name: 'reportId',
				type: 'string',
			},
			{
				name: 'reportTitle',
				type: 'string',
			},
		],
	},
	{
		type: 'skills',
		name: 'Skills 技能',
		category: nodeCategories.AI_CAPABILITY.key,
		icon: 'MagicStick',
		description: '调用Claude Agent SDK的Skills能力',
		canBeSource: true,
		canBeTarget: true,
		skillsParams: {
			skillId: '',
			skillName: '',
			prompt: '${arg1}',
		},
		outputParams: [
			{
				name: 'result',
				type: 'String',
			},
		],
	},
	{
		type: 'subFlow',
		name: '子智能体',
		category: nodeCategories.FLOW_CONTROL.key,
		icon: 'Connection',
		description: '阻塞调用其他已启用 AI Flow，并返回最终结果',
		canBeSource: true,
		canBeTarget: true,
		subFlowParams: {
			flowId: '',
			flowName: '',
			stream: true,
			paramMappings: [],
		},
		outputParams: [
			{
				name: 'result',
				type: 'Object',
			},
		],
	},
	{
		type: 'ocr',
		name: 'OCR识别',
		category: nodeCategories.AI_CAPABILITY.key,
		icon: 'ScanText',
		description: '图像文字识别，从图片中提取文本',
		canBeSource: true,
		canBeTarget: true,
		ocrParams: {
			ocrId: '',
			ocrTitle: '',
			higherAnalyze: '0',
			chatModelName: '',
			visionModelName: '',
			ocrFields: [],
		},
		inputParams: [
			{
				name: 'imageUrl',
				type: '',
			},
		],
		outputParams: [
			{
				name: 'result',
				type: 'Object',
			},
		],
	},
	{
		type: 'documentParser',
		name: '文档解析',
		category: nodeCategories.AI_CAPABILITY.key,
		icon: 'FileStack',
		description: '解析Office和PDF文档，提取文本内容',
		canBeSource: true,
		canBeTarget: true,
		documentParserParams: {
			parseStrategy: 'AUTO',
		},
		inputParams: [
			{
				name: 'fileUrl',
				type: '',
			},
		],
		outputParams: [
			{
				name: 'result',
				type: 'String',
			},
		],
	},

	// 多模态
	{
		type: 'imageGen',
		name: '图片生成',
		category: nodeCategories.MULTIMODAL.key,
		icon: 'Image',
		description: '根据文本描述生成图片',
		canBeSource: true,
		canBeTarget: true,
		imageGenParams: {
			prompt: '',
			negativePrompt: '',
			model: '',
		},
		inputParams: [],
		outputParams: [
			{
				name: 'imageUrl',
				type: 'String',
			},
			{
				name: 'result',
				type: 'String',
			},
		],
	},
	{
		type: 'voiceGen',
		name: '音频生成',
		category: nodeCategories.MULTIMODAL.key,
		icon: 'Volume2',
		description: '将文本转换为语音',
		canBeSource: true,
		canBeTarget: true,
		voiceGenParams: {
			model: 'Aliyun:qwen3-tts-flash-realtime',
			voice: 'Cherry',
			speed: 1.0,
			gain: 0,
		},
		inputParams: [
			{
				name: 'input',
				type: '',
			},
		],
		outputParams: [
			{
				name: 'audioUrl',
				type: 'String',
			},
			{
				name: 'result',
				type: 'String',
			},
		],
	},

	// 数据处理
	{
		type: 'code',
		name: '执行代码',
		category: nodeCategories.DATA_PROCESSING.key,
		icon: 'Code',
		description: '执行自定义JavaScript代码',
		canBeSource: true,
		canBeTarget: true,
		codeParams: {
			code: 'function main(args){\n  return ""\n}',
		},
		outputParams: [
			{
				name: 'result',
				type: 'Object',
			},
			{
				name: 'content',
				type: 'String',
			},
		],
	},
	{
		type: 'text',
		name: '文本节点',
		category: nodeCategories.DATA_PROCESSING.key,
		icon: 'FileText',
		description: '输出固定或动态文本内容',
		canBeSource: true,
		canBeTarget: true,
		textParams: {
			content: '',
		},
		outputParams: [
			{
				name: 'result',
				type: 'String',
			},
		],
	},
	{
		type: 'db',
		name: 'DB数据库',
		category: nodeCategories.DATA_PROCESSING.key,
		icon: 'Database',
		description: '执行数据库SQL查询',
		canBeSource: true,
		canBeTarget: true,
		dbParams: {
			sql: '',
			dbId: '',
			dbName: '',
		},
		outputParams: [
			{
				name: 'result',
				type: 'Array',
			},
			{
				name: 'content',
				type: 'String',
			},
		],
	},

	// 外部集成
	{
		type: 'http',
		name: 'HTTP请求',
		category: nodeCategories.EXTERNAL_INTEGRATION.key,
		icon: 'Globe',
		description: '发送HTTP/HTTPS请求到外部API',
		canBeSource: true,
		canBeTarget: true,
		httpParams: {
			url: '',
			method: '',
			contentType: 'application/json',
			bodyParams: [],
			paramsParams: [],
			headerParams: [],
		},
		outputParams: [
			{
				name: 'body',
				type: 'Object',
			},
			{
				name: 'status_code',
				type: 'Number',
			},
			{
				name: 'headers',
				type: 'Object',
			},
		],
	},
	{
		type: 'notice',
		name: '消息通知',
		category: nodeCategories.EXTERNAL_INTEGRATION.key,
		icon: 'Bell',
		description: '发送消息通知到外部系统',
		canBeSource: true,
		canBeTarget: true,
		noticeParams: {
			message: '',
			channelId: '',
			templateId: '',
			templateCode: '',
		},
		outputParams: [
			{
				name: 'result',
				type: 'Boolean',
			},
		],
	},
	{
		type: 'dify',
		name: 'Dify工作流',
		category: nodeCategories.EXTERNAL_INTEGRATION.key,
		icon: 'Workflow',
		description: '调用外部Dify平台的Workflow能力',
		canBeSource: true,
		canBeTarget: true,
		difyParams: {
			baseUrl: '',
			apiKey: '',
			inputs: [],
			userId: '',
			timeoutSeconds: 60,
			outputKey: 'text',
			fileMappings: [],
		},
		outputParams: [
			{
				name: 'content',
				type: 'String',
			},
			{
				name: 'workflowRunId',
				type: 'String',
			},
		],
	},
	{
		type: 'coze',
		name: 'Coze对话',
		category: nodeCategories.EXTERNAL_INTEGRATION.key,
		icon: 'Promotion',
		description: '调用Coze平台的Bot进行对话',
		canBeSource: true,
		canBeTarget: true,
		cozeParams: {
			baseUrl: 'https://api.coze.cn',
			apiKey: '',
			botId: '',
			userId: '',
			conversationId: '',
			timeoutSeconds: 60,
			inputs: [],
			outputKey: 'content',
		},
		outputParams: [
			{
				name: 'content',
				type: 'String',
			},
			{
				name: 'tokens',
				type: 'Number',
			},
			{
				name: 'conversationId',
				type: 'String',
			},
		],
	},
];

const cloneNodeConfig = <T>(value: T): T => JSON.parse(JSON.stringify(value)) as T;

export const getNodeConfig = (type: string): NodeType => {
	const nodeConfig = nodeTypes.find((node) => node.type === type) || nodeTypes[0];
	// 深拷贝节点配置，避免多个节点共享同一个对象引用
	return cloneNodeConfig(nodeConfig);
};

/**
 * 获取按分组组织的节点列表
 * @returns 分组后的节点对象，key为分组key，value为该分组下的节点数组
 */
export const getGroupedNodeTypes = () => {
	const grouped: Record<string, NodeType[]> = {};

	// 初始化所有分组
	Object.values(nodeCategories).forEach((category) => {
		grouped[category.key] = [];
	});

	// 将节点分配到对应分组
	nodeTypes.forEach((node) => {
		const category = node.category || 'other';
		if (!grouped[category]) {
			grouped[category] = [];
		}
		grouped[category].push({ ...node, name: getNodeTypeLabel(node.type), description: i18n.global.t(nodeDisplayMessages[node.type].description) });
	});

	return grouped;
};

/**
 * 获取按order排序的分组列表
 * @returns 排序后的分组数组
 */
export const getSortedCategories = () => {
	return Object.values(nodeCategories).sort((a, b) => a.order - b.order);
};

export type { NodeType };

const nodeDisplayMessages: Record<string, { name: string; description: string }> = {
	start: { name: 'aiFlowMessages.start', description: 'aiFlowMessages.startTheWorkflow' },
	end: { name: 'aiFlowMessages.end', description: 'aiFlowMessages.endTheWorkflow' },
	switch: { name: 'aiFlowMessages.branchNode', description: 'aiFlowMessages.selectExecutionBranchesByConditions' },
	variableAggregator: {
		name: 'aiFlowMessages.variableAggregation',
		description: 'aiFlowMessages.waitForActiveBranchesToFinishThenAggregateTheirVariables',
	},
	loop: { name: 'aiFlowMessages.loopNode', description: 'aiFlowMessages.repeatABusinessNodeWithIterationControl' },
	llm: { name: 'aiFlowMessages.languageModelMessage', description: 'aiFlowMessages.useALargeLanguageModelForChatAndGeneration' },
	question: { name: 'aiFlowMessages.questionClassification', description: 'aiFlowMessages.useAiToClassifyQuestions' },
	structured: { name: 'aiFlowMessages.structuredOutput', description: 'aiFlowMessages.convertAiOutputToStructuredJson' },
	String: { name: 'aiFlowMessages.undefined', description: 'aiFlowMessages.name' },
	Number: { name: 'aiFlowMessages.undefined', description: 'aiFlowMessages.age' },
	rag: { name: 'aiFlowMessages.ragKnowledgeBase', description: 'aiFlowMessages.retrieveRelevantInformationFromAKnowledgeBaseForGeneration' },
	mcp: { name: 'aiFlowMessages.mcpServiceMessage', description: 'aiFlowMessages.callAModelContextProtocolService' },
	aiData: { name: 'aiFlowMessages.aiDataQuery', description: 'aiFlowMessages.queryAModeledDatasetWithNaturalLanguageAndReturnATable' },
	report: { name: 'aiFlowMessages.aiReport', description: 'aiFlowMessages.generateAWordFileWithAnAiReportTemplateAndReturnItsUrl' },
	skills: { name: 'aiFlowMessages.skills', description: 'aiFlowMessages.useSkillsFromTheClaudeAgentSdk' },
	subFlow: { name: 'aiFlowMessages.subagent', description: 'aiFlowMessages.callAnotherEnabledAiFlowWaitForCompletionAndReturnTheFinalResult' },
	ocr: { name: 'aiFlowMessages.ocr', description: 'aiFlowMessages.extractTextFromImages' },
	documentParser: { name: 'aiFlowMessages.documentParsingMessage', description: 'aiFlowMessages.extractTextFromOfficeAndPdfDocuments' },
	imageGen: { name: 'aiFlowMessages.imageGeneration', description: 'aiFlowMessages.generateImagesFromTextDescriptions' },
	voiceGen: { name: 'aiFlowMessages.audioGeneration', description: 'aiFlowMessages.convertTextToSpeech' },
	code: { name: 'aiFlowMessages.executionCode', description: 'aiFlowMessages.runCustomJavascriptCode' },
	text: { name: 'aiFlowMessages.textNode', description: 'aiFlowMessages.outputFixedOrDynamicText' },
	db: { name: 'aiFlowMessages.database', description: 'aiFlowMessages.runASqlQuery' },
	http: { name: 'aiFlowMessages.httpRequest', description: 'aiFlowMessages.sendHttpOrHttpsRequestsToAnExternalApi' },
	notice: { name: 'aiFlowMessages.notification', description: 'aiFlowMessages.sendNotificationsToExternalSystems' },
	dify: { name: 'aiFlowMessages.difyWorkflow', description: 'aiFlowMessages.callAWorkflowOnTheDifyPlatform' },
	coze: { name: 'aiFlowMessages.cozeChat', description: 'aiFlowMessages.chatWithABotOnTheCozePlatform' },
};
export const getNodeTypeLabel = (type: string) => (nodeDisplayMessages[type] ? i18n.global.t(nodeDisplayMessages[type].name) : type);
