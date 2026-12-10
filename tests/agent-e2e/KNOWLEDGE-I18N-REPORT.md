# Knowledge I18N 回归记录

> 历史验收报告：代码评审和智能巡检已于 2026-11-16 退役，下文相关路径仅记录当时结果，不再属于当前测试范围。

日期：2026-10-15。测试目标：`knowledge-i18n/pigx-ui-vue` worktree，分支以任务清单为准。

## 环境与边界

- 真实 Vue 页面，独立 Chromium 会话。前端为 `http://127.0.0.1:8888`。
- 将 workspace `startup.sh` 原样复制到任务根后，以 `--frontend` 启动 worktree。没有启动后端，没有执行生产构建。
- 测试配置沿用 `e2e 0.19.0` / `@e2e-dev/web 0.14.0`。依赖按 frozen lock 安装。
- 在线推理使用现有配置的 `chatgpt.responses/gpt-6.1-sol`，关闭动作回放缓存。
- 所有目标源站 `/api/` 请求被隔离。仅接受显式列出的 GET，未知接口返回 501 并使断言失败。所有业务写请求失败，无真实数据副作用。
- 每个页面通过顶部“更多”菜单实际切换语言。断言页面可见、正文非空、英文控件与占位符无中文、无未解析 key，并核对具体英文文案。
- 用户数据与后端字典国际化不属于前端固定文案覆盖。测试使用英文虚构数据或空列表。CRM 页面保留三个既有业务示例值，仅对“上海云启科技有限公司”“王晓峰”“PIG AI 知识库”作精准豁免；其他中文仍检查。

## 覆盖表

| 场景 | 预期界面 | 请求与副作用 | 模式 |
| --- | --- | --- | --- |
| 34 个 Knowledge 功能入口 | 中文可读，切换英文后固定文案、控件标题和占位符完整 | 显式 GET fixture，无业务写入 | 隔离 |
| aiEmbedStore 新增表单 | 英文必填提示，取消关闭表单，切回中文 | 校验失败不得提交 | 隔离 |
| aiDocument / Upload 中文 | 1 KB 下限与 10 MB 上限提示保留参数 | 不发送上传请求 | 隔离 |
| aiDocument / Upload 英文 | 英文限制提示无残留中文且参数正确 | 不发送上传请求 | 隔离 |
| aiProofreading / AiDocumentEditor | 英文 Bold / 中文粗体工具栏切换，正文不丢失 | 不保存、不执行校对 | 隔离 |

页面入口：aiDataset、aiChatRecord、aiCodeReview、aiDataTable、aiTerminology、aiDocument、aiStorage、aiEditor、aiPoster、aiFlow、aiRisk、aiExpert、aiModel、ocr、aiPromptTemplate、aiData、apiSkills、aiDatasource、aiSkills、aiEmbedStore、aiReport、aiSecurity、aiMcpConfig、aiOffice/crmAgent、aiSlice、aiTender、aiOpsInspection、aiChat、aiBill、aiGateway、aiWritter/templates、aiProofreading、aippt、aiDataReport。

总计 38 条。页面入口覆盖不等于所有弹窗、节点、表单、错误分支均已覆盖。

在线模式的页面切换、打开表单、表单操作、正文输入由 `agent.act` 执行。文件注入和短暂上传错误通知断言使用确定性驱动，防止提示消失导致误报。所有验收均由确定性断言决定。

## 预检与调整

以下是开发期间的 fixture 预检，不作为最终验收。

| 轮次 | 结果 | 耗时 | 输出目录 | 原因与调整 |
| --- | --- | --- | --- | --- |
| fixture 1 | 1 失败 | 1.34 秒 | `.e2e/knowledge-i18n-fixture` | startup 外层会话结束后服务退出。保持启动父 shell 会话后服务持续可用。 |
| fixture 2 | 1 失败 | 12.46 秒 | `.e2e/knowledge-i18n-fixture-2` | 菜单 fixture 缺少 `/index` componentPath。按当前动态路由协议补齐。 |
| fixture 3 | 1 失败 | 6.01 秒 | `.e2e/knowledge-i18n-fixture-3` | 缺少 `yes_no_type` 字典 fixture。补充显式只读 mock。 |
| fixture 全入口预检 | 8 通过、3 失败、1 中断、23 未执行 | 67.60 秒 | `.e2e/knowledge-i18n-fixture-all` | 活跃 HMR 使 aiDataTable 菜单状态消失；aiStorage/stats 和 aiRisk 缺少 mock，已按源码补齐。主动中断，等待源码稳定。 |

开发期 HMR 曾触发 `Cannot access i18n before initialization`。由主任务修正 `hooks/message.ts` 顶层 i18n 访问。最终结果以稳定源码复测为准。

## 正式执行

正式确定性首轮：38 条中 27 条通过、11 条失败，耗时 106.44 秒，退出码 1。输出：`.e2e/knowledge-i18n-baseline`，请求证据：`.e2e/knowledge-i18n-baseline-evidence`。

失败归因：

- 测试缺陷：aiExpert 缺少 desktop/list mock、ocr 缺少 page mock、aiBill 缺少 sum mock；aiWritter 文案选择器应为 Template name；aiPoster CSS 将按钮正文转为大写；aippt 实际列表路由必须以 `/index` 结尾。已按源码修正。
- 产品缺陷：aiOffice 的示例按钮和初始欢迎语未随语言切换；aiTender 空模型提示保持中文；aiChat 输入框占位符保持中文。
- 产品缺陷：AiDocumentEditor 切换语言后 TinyMCE 抛出 `Node cannot be null or undefined`，工具栏缺失。此问题分别被页面异常断言和共享编辑器用例捕获。
- aiPoster 的框架可访问性快照还保留旧中文 textbox 名称。固定文案断言失败本身来自大小写，不能将其计为占位符缺陷的独立确认。后续核对组件修复与 DOM 证据。

产品修复由主任务负责。

第一次定向复测：11 条中 10 条通过、1 条失败，耗时 26.20 秒，退出码 1。输出：`.e2e/knowledge-i18n-baseline-retest-1`。

- CRM、Tender、Chat 残留文案修复通过。fixture 与 marker 修复通过。
- TinyMCE 无未捕获异常，英文 Bold / 中文粗体切换及正文保留通过。
- aiProofreading 页面仍显示中文字体/字号标签“仿宋体”“小四”。工具栏恢复后此分支可见，被页面文案断言发现，并在第二次定向复测前修复。

第二次定向复测：aiProofreading 页面与共享 AiDocumentEditor 共 2 条全部通过，耗时 5.57 秒，退出码 0。输出：`.e2e/knowledge-i18n-baseline-retest-2`。字体和字号仅翻译显示标签，正文保持断言继续通过。

确定性结果：首轮 27 条通过，失败项经两轮定向复测取得通过证据。第二次复测包含一条重复的编辑器验证，不能将各轮通过数量简单相加。38 条范围均有通过证据。

在线 Agent 首轮：38 条中 32 条通过、6 条失败，耗时 1191.03 秒，退出码 1，132 次模型调用、805628 tokens。输出 `.e2e/knowledge-i18n-online`，请求证据 `.e2e/knowledge-i18n-online-evidence`。

6 个失败项为 aiStorage、aippt、新增向量库校验、中英文 Upload、共享 AiDocumentEditor。它们的界面动作和文案断言均完成，随后在请求白名单断言中失败：耗时超过 60 秒时，应用发起 `GET /auth/token/check_token`，fixture 错写成 `/admin/token/check_token`。按 `src/api/login/index.ts` 修正为真实路径，返回远期过期时间；没有放宽未知请求规则。编辑器首轮输入与中英切换动作耗时分别为 9.58、133.85、13.12 秒，低于原有单用例 240 秒超时。

同时将中英文 Upload 的下限、上限断言限定到 `.el-message`，确保验证实际错误通知，而不是表单内的静态限制说明。6 条定向复测保持原模型和超时，aiStorage 额外等待应用真实 60 秒定时查询命中，再核对无异常和无业务写入。

定向复测命令的首次调用误用 `--test-name-pattern`，CLI 在执行前拒绝，退出码 2，没有执行用例或调用模型。改为 CLI 支持的 `--grep`。

在线 Agent 定向复测：6 条全部通过，耗时 417.50 秒，退出码 0，36 次模型调用、233795 tokens。输出 `.e2e/knowledge-i18n-online-retest-1`，请求证据 `.e2e/knowledge-i18n-online-retest-1-evidence`。6 项的 `unexpected` 均为空，非 GET 请求均为 0。aiStorage、向量库表单、英文 Upload、共享编辑器各记录 1 次真实 token 定时查询。aiStorage 用例耗时 61.33 秒，明确等待了应用定时器；编辑器复测耗时 75.64 秒，中英工具栏与正文保留均通过。

最终在线结果：首轮 32 条通过，加上 6 个失败项定向复测通过，38 条范围均有在线 Agent 通过证据。这不是单轮 38/38 通过。两轮在线共 168 次模型调用、1039423 tokens；动作回放缓存关闭，服务端模型 token 缓存仍由提供方统计。

测试代码 ESLint、Prettier 检查与 `git diff --check` 通过。测试结束后执行任务目录 `startup.sh --frontend --stop`，确认 Vite PID 71296 退出、8888 端口无监听。后端未启停。

```sh
E2E_EVIDENCE_DIR=.e2e/knowledge-i18n-baseline-evidence pnpm --dir tests/agent-e2e test specs/knowledge-i18n.e2e.ts --no-cache --output .e2e/knowledge-i18n-baseline
E2E_MODEL_ID=gpt-6.1-sol E2E_EVIDENCE_DIR=.e2e/knowledge-i18n-online-evidence pnpm --dir tests/agent-e2e test:ai specs/knowledge-i18n.e2e.ts --no-cache --output .e2e/knowledge-i18n-online
E2E_MODEL_ID=gpt-6.1-sol E2E_VERIFY_TOKEN_POLL=1 E2E_EVIDENCE_DIR=.e2e/knowledge-i18n-online-retest-1-evidence pnpm --dir tests/agent-e2e test:ai specs/knowledge-i18n.e2e.ts --grep 'I18N (aiStorage|aippt|aiEmbedStore: 英文|shared)' --no-cache --output .e2e/knowledge-i18n-online-retest-1
```

命令从 worktree 仓库根执行。`.e2e` 输出位于测试包目录，所有轮次分别保留。定向复测使用新输出目录，不覆盖首轮证据。

## 未覆盖

- 旧 `Editor` 组件只在 aiSlice/form.vue 挂载。当前 aiSlice/index.vue 没有可见操作调用该表单，卡片使用 MarkdownDrawer。未为测试新增产品入口，因此旧 Editor 无页面 E2E 证据。
- AiDocumentEditor 正在进行 AI 流式编辑时延迟切换语言的分支，没有在线生成覆盖。
- CodeEditor、MindMap、TagList、MdRenderer 的所有深层操作没有单独穷尽。
- 未执行真实后端联调、模型生成、上传成功、删除和导出。没有生成真实业务数据。
- 本报告不保证 ASD-STE100 官方词典或认证合规。中英文语义与术语仍需结合静态校对。

## 本地合入复核

已协调后续基线聊天交互与本任务翻译：保留 Alt+Enter 换行，以及 React 模型菜单、推荐问题折叠布局。Vue 键盘处理函数与基线逐字相同，聊天输入 SFC 编译、定向 ESLint 和 Prettier 通过。React 应用 TypeScript 检查、定向 ESLint/Prettier、4 个相关测试文件共 12 项测试通过。测试中关闭按钮定位已限定到弹窗底部，避免与翻译后的右上角关闭图标重名。此次未重跑全量在线 Agent 回归；以上在线结果属于实现阶段。
