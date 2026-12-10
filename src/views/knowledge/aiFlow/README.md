# AI Flow 工作流编排模块

AI Flow 是管理端的可视化 AI 工作流编排模块，负责工作流列表管理、DSL 编辑、节点校验、调试执行与发布。画布使用 Vue 3、Element Plus 和 jsPlumb；`useFlowExecution.ts` 管理执行生命周期，`mixins/Node.ts` 仅保留 Options API 兼容入口。

## 页面入口

模块有两个明确入口：

- 动态菜单 `/knowledge/aiFlow/index` 加载 `index.vue`，提供工作流列表、新增、编辑、复制、导入、导出、删除和挂载入口。
- 静态路由 `/aiFlow/process/:id` 加载 `designer.vue`，提供指定工作流的可视化编排页面。

列表页点击“编排”后进入设计器。不要把 `index.vue` 当成画布，也不要引用已不存在的 `manage/` 目录。

## 目录职责

```text
aiFlow/
├── index.vue                     # 工作流列表入口
├── form.vue                      # 新增/编辑弹窗
├── mount.vue                     # 链接、Iframe、脚本挂载信息
├── designer.vue                  # 设计器状态与 jsPlumb 编排
├── Toolbar.vue                   # 校验、设置、保存与发布
├── BottomToolbar.vue             # 节点入口、缩放、运行
├── NodeItem.vue                  # 画布节点容器与端口
├── NodePanel.vue                 # 节点配置面板路由器
├── NodeContextMenu.vue           # 节点选择菜单
├── NodeMoreMenu.vue              # 节点复制、删除、替换
├── ExecutionPanel.vue            # 调试、结果与追踪
├── CheckListPanel.vue            # 全局工作流校验结果
├── EnvSettingsPanel.vue          # 环境变量草稿与提交
├── nodes/
│   ├── nodeTypes.ts              # 24 种节点的注册表和默认 DSL
│   └── *Node.vue                 # 节点摘要组件
├── panels/
│   ├── *Panel.vue                # 各节点配置面板
│   ├── components/               # 多面板复用的类型化输入组件
│   └── composables/useNodePanel.ts
├── composables/useFlowExecution.ts # HTTP/SSE 执行与清理生命周期
├── mixins/Node.ts                # 设计器执行兼容适配与执行顺序
├── types/                        # 节点与面板类型
├── utils/
│   ├── nodeValidation.ts         # 共享节点校验注册表
│   ├── workflowGraph.ts          # 图遍历纯函数
│   ├── workflowPersistence.ts    # DSL 加载与兼容迁移
│   └── executionParams.ts        # 执行参数归一化
└── styles/flow.scss              # `.ai-flow-scope` 下的设计器样式
```

`NodeItem.vue` 和 `NodePanel.vue` 通过 `import.meta.glob(..., { eager: true })` 按组件名发现节点与面板。新增类型时仍需显式注册默认配置、校验规则和后端执行能力；只有新增 Vue 文件并不会形成完整节点。

## 状态与 DSL

设计器保存的 `dsl` 是 JSON 字符串，当前持久化结构为：

```ts
interface WorkflowState {
	nodes: Node[];
	connections: Connection[];
	env: Array<{ id?: string; name: string; value: unknown }>;
	greeting: string;
	questions: unknown[];
}
```

- `designer.vue` 是设计器状态的唯一持有者，子组件通过现有设计器上下文读取或调用明确动作。
- `workflowPersistence.ts` 负责解析服务端 DSL，并把历史字段 `greetingText` 迁移为 `greeting`。
- 加载失败时必须保留错误态并禁止保存，不能创建空流程后覆盖远端数据。
- “保存”只更新 DSL；“保存并发布”才写入 `enabled: '1'`。
- 环境变量面板使用本地草稿，确认后才提交到设计器状态。

连接使用以下最小结构：

```ts
interface Connection {
	sourceId: string;
	targetId: string;
	portIndex?: number;
}
```

`portIndex` 用于 `switch` 和 `question` 等多出口节点。涉及上游参数时必须遍历全部入边并使用访问集合防止环路，不能只处理第一条入边。

## 内置节点

当前 `nodeTypes.ts` 注册 24 种节点：

| 分组     | 节点类型                                                                                             |
| -------- | ---------------------------------------------------------------------------------------------------- |
| 流程控制 | `start`、`end`、`switch`、`loop`、`subFlow`                                                          |
| AI 能力  | `llm`、`question`、`structured`、`rag`、`mcp`、`aiData`、`report`、`skills`、`ocr`、`documentParser` |
| 多模态   | `imageGen`、`voiceGen`                                                                               |
| 数据处理 | `code`、`text`、`db`                                                                                 |
| 外部集成 | `http`、`notice`、`dify`、`coze`                                                                     |

节点默认值、输入输出参数和分类以 `nodes/nodeTypes.ts` 为准；面板展示不能另建一份不同的默认协议。

### Loop 契约

当前前后端协议下，循环节点：

- `loopParams.maxIterations` 表示最大循环次数。
- `loopParams.childNodes` 在当前 UI 和校验器中只允许 1 个业务节点。
- `start`、`end`、`loop`、`switch`、`question` 不能作为循环体节点。
- `loopParams.childConnections` 为历史 DSL 兼容字段；单循环体节点模式下保持空数组。
- 循环体可以通过 `${loop.index}` 访问默认迭代索引，也可以使用配置后的 `${loop.<iterationVarName>}`；`${loop.total}` 表示总次数。

输出契约为：

```ts
[
	{ name: 'results', type: 'String' },
	{ name: 'iterations', type: 'Number' },
];
```

`results` 的值是“JSON 数组序列化后的字符串”，不是前端 `Array`。当前后端 `AiFlowContext` 使用 JSON 序列化收集结果，`LoopNodeCmp` 的初始值也是字符串 `"[]"`，因此文档和前端默认类型统一为 `String`。如果后端以后改为原生数组，必须同步修改后端协议、`nodeTypes.ts`、`LoopPanel.vue`、参数转换和回归验证。

## 校验与执行

### 校验

`CheckListPanel.vue` 负责工作流级规则：

- 必须且只能有一个开始节点，并至少有一个结束节点。
- 开始节点不能有入边，结束节点不能有出边。
- 检查孤立节点、非法连线和循环依赖。
- 对每个节点调用 `utils/nodeValidation.ts` 的共享校验器。

节点面板的即时校验和发布前全局校验必须复用相同的字段语义。Loop 的子节点也必须递归使用共享校验器。

### 执行

`ExecutionPanel.vue` 收集开始节点参数，`useFlowExecution.ts` 管理运行状态及 HTTP/SSE 生命周期，`mixins/Node.ts` 把旧 Options API 调用转发到该控制器。执行层需要遵守：

- `0`、`false` 是有效输入，只有 `null`、`undefined` 和空字符串属于空值。
- 时间字段统一使用毫秒。
- 执行前显式检查开始节点存在。
- 环境变量在一次执行开始时创建快照，不写入 `window`。
- 组件卸载、关闭面板或开始新执行前清理旧 SSE 和事件监听器。

## 新增节点

以下步骤缺一不可。示例节点类型使用 `custom`。

### 1. 注册默认配置

先在 `types/node.ts` 的 `NODE_TYPE_NAMES`、`NodeParamsByType` 和节点参数字段映射中声明契约，再在 `nodes/nodeTypes.ts` 的 `nodeTypes` 注册默认值。`NodeType` 会直接复用该契约，不要在注册表中重复声明参数结构：

```ts
export interface CustomParams {
	prompt?: string;
}

export interface NodeParamsByType {
	custom: CustomParams;
}

{
	type: 'custom',
	name: '自定义节点',
	category: nodeCategories.AI_CAPABILITY.key,
	canBeSource: true,
	canBeTarget: true,
	customParams: { prompt: '' },
	inputParams: [],
	outputParams: [{ name: 'result', type: 'String' }],
}
```

默认对象必须可序列化，不要存放组件实例、函数或浏览器全局对象。

### 2. 添加节点摘要组件

创建 `nodes/CustomNode.vue`，组件名必须是 `CustomNode`，并通过只读 `node` prop 展示摘要。`NodeItem.vue` 会按 `{Type}Node` 命名规则发现它。

### 3. 添加配置面板

创建 `panels/CustomPanel.vue`，组件名必须是 `CustomPanel`。面板应：

- 使用 Composition API、`<script setup lang="ts">` 和显式 props。
- 复用 `useNodePanel()` 管理输入输出和上游参数。
- 输入参数模板与现有布局一致时，复用 `panels/components/InputParamsEditor.vue`。
- 暴露 `validate()`，返回统一的 `{ valid, errors }`。
- 不直接改写 props 引用；需要编辑复杂对象时先建立本地草稿，再通过明确动作提交。

`NodePanel.vue` 会按 `{Type}Panel` 命名规则发现面板。

### 4. 注册共享校验

在 `utils/nodeValidation.ts` 为 `custom` 注册字段规则，并在浏览器中验证有效、缺字段和边界输入。不要只在面板内部实现校验，否则发布前检查会漏检。

### 5. 实现后端协议

后端必须同步增加节点类型常量、DSL 参数模型、执行组件和输出字段。前后端的参数名与类型必须完全一致，尤其是 `String`、`Number`、`Boolean`、`Object`、`Array` 的转换约定。

### 6. 验证

至少验证：

```bash
pnpm exec eslint src/views/knowledge/aiFlow --ext .vue,.ts,.js,.mjs
pnpm exec prettier --check src/views/knowledge/aiFlow
pnpm build
```

随后在浏览器完成新增节点、配置、连线、保存草稿、重新加载、发布和运行回归。

## 维护约束

- 保持 `index.vue` 和 `designer.vue` 为入口与编排层，不在其中继续堆叠节点专属逻辑。
- 可复用的图遍历、校验和参数转换写成纯函数，并通过类型检查和浏览器回归验证。
- 组件事件、props 和注入上下文应有明确契约；禁止新增无边界的 `any`。
- 全局样式必须位于 `.ai-flow-scope` 下，并覆盖现有深色主题变量。
- 删除节点或页面前同时检查静态路由、后端动态菜单、SQL seed 和 `import.meta.glob` 的可达性。
- 不要恢复已经没有消费者的执行器类型、Flow 工具类或通用工具副本；需要能力时优先复用当前执行与工具入口。
