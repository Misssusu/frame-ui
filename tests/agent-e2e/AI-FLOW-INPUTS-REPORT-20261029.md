# AI Flow 输入编辑器重构 Agent E2E 报告

日期：2026-10-29（Asia/Shanghai）。被测业务提交：`26e973e21`，分支 `ai-dev-next`。

结论：确定性完整基线 7/7 通过；在线首轮 5 条通过、2 条超时；HTTP、RAG 各定向复测 1 条通过。7 种迁移面板均取得在线通过证据，但不能表述为首轮全部通过。未确认本次重构引入的产品缺陷；在线耗时稳定性未得到证明。

## 环境与边界

- 复用运行中的 Vue 开发服务 `http://127.0.0.1:8888`，被测路由 `/#/aiFlow/process/fixture-inputs`；未重启服务、启动后端或执行生产构建。
- `e2e 0.19.0`、`@e2e-dev/web 0.14.0`、Chromium、1440 × 1000、macOS arm64、Node.js 22.22.3。未升级依赖。
- 在线模型：`chatgpt.responses/gpt-6.1-sol`，使用现有 ChatGPT 授权；所有在线运行都带 `--no-cache`，不是动作回放。报告中的 token cached 比例是供应方输入缓存，不是框架动作缓存。
- 用例：[specs/ai-flow-inputs.e2e.ts](specs/ai-flow-inputs.e2e.ts)。复用 `support/knowledge-i18n.ts` 的隔离登录、公共接口 fixture、Agent/确定性分支和运行错误断言。
- 每条用例使用独立浏览器会话、虚构 source → target → finish 流程。通过浏览器加载生产节点注册表生成默认配置；不替换真实页面组件，不直接改写 Vue 内部状态完成交互。
- 仅拦截当前源站 `/api/` 业务请求，未声明接口返回 501 并记录失败。业务保存仅进入 mock，真实后端写入为 0，无真实数据需要清理。
- 每条用例 8 个 `agent.act` 目标：打开、添加、改名、选择变量、关闭、重开、删除、保存。初始化、最终保存前关闭面板和确定性断言由驱动完成。最终两轮复测各记录 19 次模型调用；在线首轮共 120 次。

## 覆盖表

每种面板的共同断言：初始 original 一行 → 添加后两行 → 第二行改名 added → 选择 source.query → 关闭重开仍保留 added/query → 删除 original 后仅剩 added → 保存一次。校验 PUT payload 中目标节点 `inputParams` 精确为 `[{ name: 'added', type: 'source.query' }]`，原有上游输出与连接保留，`enabled` 不存在，不发布。未知 API 请求和浏览器运行错误必须为空。

| 面板 | 确定性 | 在线首轮 | 定向复测 | 请求与副作用 | 边界 |
| --- | --- | --- | --- | --- | --- |
| LLM | 通过 | 通过 | 无需 | 1 次隔离草稿 PUT | 隔离 |
| Coze | 通过 | 通过 | 无需 | 1 次隔离草稿 PUT | 隔离 |
| HTTP | 通过 | 240s 超时 | 通过 | 复测 1 次隔离草稿 PUT | 隔离 |
| Dify | 通过 | 通过 | 无需 | 1 次隔离草稿 PUT | 隔离 |
| Structured | 通过 | 通过 | 无需 | 1 次隔离草稿 PUT | 隔离 |
| DB | 通过 | 通过 | 无需 | 1 次隔离草稿 PUT | 隔离 |
| RAG | 通过 | 240s 超时 | 通过 | 复测 1 次隔离草稿 PUT | 隔离 |

## 各轮结果

统计仅包含本轮 `selected: true` 的用例。runner 扫描到但未选中的其他功能会列为 skipped，不属于本功能覆盖结果。所有实际执行项均为一次 attempt，未启用自动重试。

| 轮次 | 通过 | 失败 | 超时 | 选中但跳过 | flaky / interrupted | 耗时 | 退出码 | 原始报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 基线调试 1 | 0 | 1 | 0 | 0 | 0 / 0 | 11.68s | 1 | [报告](.e2e/ai-flow-baseline/report.json) |
| 基线调试 2 | 0 | 1 | 0 | 0 | 0 / 0 | 2.44s | 1 | [报告](.e2e/ai-flow-baseline-2/report.json) |
| 确定性完整基线 | 7 | 0 | 0 | 0 | 0 / 0 | 27.01s | 0 | [报告](.e2e/ai-flow-baseline-3/report.json) |
| 在线首轮 | 5 | 0 | 2 | 0 | 0 / 0 | 1183.85s | 1 | [报告](.e2e/ai-flow-online/report.json) |
| HTTP 在线复测 | 1 | 0 | 0 | 0 | 0 / 0 | 126.64s | 0 | [报告](.e2e/ai-flow-retest-http/report.json) |
| RAG 在线复测 | 1 | 0 | 0 | 0 | 0 / 0 | 170.51s | 0 | [报告](.e2e/ai-flow-retest-rag/report.json) |

## 失败归因与调整

1. 基线调试 1：公共 fixture 初始页面尚未完成路由初始化即跳转，路由恢复覆盖了目标地址。补上列表页就绪断言；属于测试等待缺失。
2. 基线调试 2：当前版本 locator 不支持 `.locator()` 链式方法。改用完整 CSS selector；属于测试 API 使用错误。
3. 在线 HTTP 首轮：总用例 240s 超时。首次点选 Element Plus combobox 被占位层拦截，Agent 随后点击可见占位文字并选择 query；失败截图显示第二行已选 query，尚未保存。轨迹：[HTTP 首轮](.e2e/ai-flow-online/results/ai-flow-inputs-ai-flow-http-7bc4862f7514320c/trace.md)。
4. 在线 RAG 首轮：变量选择一步耗时约 153.65s，后续重开后的名称及引用断言已通过，在删除步骤触及总用例 240s 上限。轨迹：[RAG 首轮](.e2e/ai-flow-online/results/ai-flow-inputs-ai-flow-rag-e2f5da36524f676a/trace.md)。
5. 仅提高本功能在线用例总预算至 480s，确定性仍为 45s。保持模型、动作指令、断言与无缓存设置不变。HTTP 与 RAG 使用两个独立进程并行定向复测，分别通过；未修改产品代码。480s 预算下没有重新运行其他已通过的五种面板，预算调整不改变业务断言。

首轮命令虽带 `--workers 3`，同一文件内用例仍顺序执行。耗时约 19 分 44 秒；定向复测使用独立浏览器进程，输出目录不同。各轮 `evidence/*.json` 保存虚构业务请求与实际草稿 payload；首轮失败未覆盖。

## 未覆盖与限制

- 关闭后重开同一节点已覆盖；切换到另一节点再切回、页面刷新后的后端持久化未覆盖。
- 未验证真实后端、模型生成、数据库查询、Coze/Dify/HTTP 外部调用、发布与执行链路。
- 未进行深色主题、移动视口、多浏览器或像素级视觉对比。
- 只覆盖此次迁移的 7 个输入面板；其他面板与已删除的无消费者校验函数不新增 E2E。
- 两条首轮超时保留为稳定性记录。复测通过只说明对应交互可完成，不证明模型时延稳定。

## 验证与操作记录

读取技能及本地运行规范 → 核对业务提交和服务 → 复用现有测试包与 fixture → 新增单个参数化用例文件 → 修正两处测试问题 → 完整确定性基线 → 无缓存在线首轮 → 阅读失败 trace、screen 和请求 → 仅调整用例预算并定向复测 → 保存本报告。

新增测试文件的 TypeScript 检查、ESLint、Prettier 和 `git diff --check` 均通过。测试未引入业务源码改动。报告与测试文件留在工作区，未推送。

## 复跑命令

从 `pigx-ui-vue` 根目录运行，每次使用新输出目录避免覆盖证据：

```bash
# 确定性基线
E2E_EVIDENCE_DIR=.e2e/ai-flow-baseline-new/evidence pnpm --dir tests/agent-e2e test specs/ai-flow-inputs.e2e.ts --output .e2e/ai-flow-baseline-new --trace on

# 完整在线验收；单条总预算 480s，关闭动作回放缓存
E2E_EVIDENCE_DIR=.e2e/ai-flow-online-new/evidence pnpm --dir tests/agent-e2e test:ai specs/ai-flow-inputs.e2e.ts --no-cache --output .e2e/ai-flow-online-new --trace on

# 定向复测示例；RAG 将 http 换成 rag
E2E_EVIDENCE_DIR=.e2e/ai-flow-http-new/evidence pnpm --dir tests/agent-e2e test:ai specs/ai-flow-inputs.e2e.ts --grep http --no-cache --output .e2e/ai-flow-http-new --trace on
```
