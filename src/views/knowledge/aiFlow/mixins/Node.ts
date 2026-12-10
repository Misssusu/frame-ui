import { i18n } from '/@/i18n';
import { Node, Connection, ParamItem, ExecutionContext } from '../types/node';
import { executeFlow, executeFlowSSEWithChat } from '/@/api/knowledge/aiFlow';
import { generateUUID } from '/@/utils/other';
import { isBranchNodeType } from '../nodes/nodeTypes';
import { useFlowExecution, type FlowExecutionHost, type FlowExecutionRequest, type FlowSseResult } from '../composables/useFlowExecution';

const executionDependencies = {
	executeHttp: executeFlow,
	executeSse: executeFlowSSEWithChat,
	createConversationId: generateUUID,
};

interface NodeMixinRuntime extends FlowExecutionHost {
	$route: {
		params: {
			id: string | number | null;
		};
	};
	nodes: Node[];
	connections: Connection[];
	startNodeParams: ParamItem[];
	startNodePrologue: string;
	deepClone<T>(value: T): T;
	runWorkflow(params?: ParamItem[] | null): Promise<ExecutionContext>;
}

function getExecutionController(host: FlowExecutionHost) {
	return useFlowExecution(host, executionDependencies);
}

// Define the mixin as a Vue component options object
export default {
	data() {
		return {
			id: null,
			form: {},
			env: [],
			nodes: [],
			connections: [],
			isStream: true,
			startNodeParams: [],
			showExecutionPanel: false,
			// VueUse状态
			conversationId: '',
			isRunning: false,
			connectionState: 'idle',
			executionResult: null,
			executionRunId: 0,
			executionNodes: [],
			executionTime: 0,
			totalTokens: 0,
			sseCleanupFn: null,
		};
	},
	created(this: NodeMixinRuntime) {
		// 从路由参数中获取id
		this.id = this.$route.params.id;
		if (!this.conversationId) {
			this.conversationId = generateUUID();
		}
	},
	computed: {
		/**
		 * 计算工作流的执行顺序
		 * @returns {Node[]} 按执行顺序排列的节点数组
		 */
		workflowExecutionOrder(this: NodeMixinRuntime): Node[] {
			// 初始化访问记录和执行顺序数组
			const visited = new Set<string>();
			const executionOrder: Node[] = [];

			// 解构获取节点和连接信息
			const { nodes, connections } = this;

			// 查找开始节点
			const startNode = nodes.find((node: Node) => node.type === 'start');
			if (!startNode) {
				return [];
			}

			/**
			 * 深度优先搜索遍历节点
			 * @param {string} nodeId - 当前节点ID
			 * @param {string[]} path - 当前路径
			 * @param {number|null} branchIndex - 分支索引
			 */
			const dfs = (nodeId: string, path: string[] = [], branchIndex: number | null = null): void => {
				// 检查循环依赖
				if (visited.has(nodeId)) {
					if (path.includes(nodeId)) {
						return;
					}
					return;
				}

				// 获取当前节点
				const currentNode = nodes.find((node: Node) => node.id === nodeId);
				if (!currentNode) {
					return;
				}

				// 标记节点为已访问
				visited.add(nodeId);
				path.push(nodeId);

				// 计算属性只返回执行快照，不修改设计器中的节点状态。
				const executionNode = branchIndex === null ? { ...currentNode } : { ...currentNode, _branchIndex: branchIndex };
				executionOrder.push(executionNode);

				// 获取所有出边并按端口索引排序
				const outgoingConnections = connections
					.filter((conn: Connection) => conn.sourceId === nodeId)
					.sort((a: Connection, b: Connection) => (a.portIndex || 0) - (b.portIndex || 0));

				// 根据节点类型处理后续节点
				if (isBranchNodeType(currentNode.type)) {
					// 分支节点：为每个分支的节点添加分支索引
					outgoingConnections.forEach((conn: Connection) => {
						dfs(conn.targetId, [...path], conn.portIndex || 0);
					});
				} else {
					// 普通节点：继承当前分支索引
					outgoingConnections.forEach((conn: Connection) => {
						dfs(conn.targetId, [...path], branchIndex);
					});
				}
			};

			// 从开始节点开始遍历
			dfs(startNode.id);

			return executionOrder;
		},

		startNodePrologue(this: NodeMixinRuntime): string {
			const startNode = this.nodes.find((node: Node) => node.type === 'start');
			if (!startNode?.enablePrologue || typeof startNode.prologue !== 'string') return '';
			return startNode.prologue.trim();
		},
	},
	methods: {
		/**
		 * 深拷贝对象
		 * @param {T} obj - 要拷贝的对象
		 * @returns {T} 拷贝后的对象
		 */
		deepClone<T>(obj: T): T {
			return JSON.parse(JSON.stringify(obj));
		},

		safeCleanupSSE(this: NodeMixinRuntime): void {
			getExecutionController(this).safeCleanupSSE();
		},

		resetConnection(this: NodeMixinRuntime): void {
			getExecutionController(this).resetConnection();
		},

		resetConversation(this: NodeMixinRuntime): void {
			getExecutionController(this).resetConversation();
		},

		async executeWithTimeout(
			this: FlowExecutionHost,
			params: Omit<FlowExecutionRequest, 'conversationId'>,
			timeoutMs: number = 300000,
			executionRunId: number = this.executionRunId
		): Promise<FlowSseResult | null> {
			return getExecutionController(this).executeWithTimeout(params, timeoutMs, executionRunId);
		},

		/**
		 * 处理工具栏运行按钮点击
		 */
		handleRunClick(this: NodeMixinRuntime): void {
			// 获取开始节点
			const startNode = this.nodes.find((node: Node) => node.type === 'start');
			if (!startNode) {
				this.$message.error(i18n.global.t('aiFlowMessages.theWorkflowNeedsAStartNodeBeforeItCanRun'));
				return;
			}
			const hasStartParams = Boolean(startNode?.outputParams?.length);
			const hasPrologue = Boolean(this.startNodePrologue);
			if (hasStartParams || hasPrologue) {
				this.startNodeParams = this.deepClone(startNode?.inputParams || []);
				this.showExecutionPanel = true;
			} else {
				// 如果没有参数，直接运行
				this.runWorkflow();
			}
		},

		async runWorkflowSSE(this: NodeMixinRuntime, params: ParamItem[] | null = null): Promise<ExecutionContext> {
			return getExecutionController(this).runWorkflowSSE(params);
		},

		async executeWithHTTP(this: NodeMixinRuntime, context: ExecutionContext, executionRunId: number = this.executionRunId): Promise<void> {
			return getExecutionController(this).executeWithHTTP(context, executionRunId);
		},

		async runWorkflow(this: NodeMixinRuntime, params: ParamItem[] | null = null): Promise<ExecutionContext> {
			return getExecutionController(this).runWorkflow(params);
		},
	},
};
