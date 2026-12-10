# aiFlow 变量传递优化复验 — Vue

2026-10-29（Asia/Shanghai）。确定性首轮 6/9 通过、3 条失败；修正测试数据后定向复测 3/3 通过。在线模板场景 2/2、手动编辑场景 3/3 首轮通过。

## 环境与边界

- 分支 ai-dev-next，保留原有未提交改动；复用本地服务 http://127.0.0.1:8888。
- e2e 0.19.0、@e2e-dev/web 0.14.0、Node 22.22.3、Chromium；未升级依赖。
- 模型 chatgpt.responses/gpt-6.1-sol，沿用已有授权；所有在线轮次使用 --no-cache，是真实在线推理。供应方 cached tokens 不等于动作回放。
- 真实页面、独立浏览器上下文、虚构账号和业务数据，限定 /api/ 请求拦截，未知接口失败。保存请求不进入真实后台，没有真实业务数据副作用，无须清理。
- 未启动或重启服务，未执行生产构建。

## 紧凑覆盖表

| 场景 | 界面预期 | 请求/副作用断言 | 模式 |
| --- | --- | --- | --- |
| LLM 模板引用 | 自动补齐 arg1/profile，对象属性和重复引用去重；引用中禁止删除 | 来源绑定保留；移除引用不丢配置；保存重开及手动清理正确；不发布 | 隔离，确定性 + Agent |
| 图片生成 | 复杂表达式不推断，subject 去重，prompt/image 保留 | 保存 DSL 保留固定绑定与新变量，重开无重复 | 隔离，确定性 + Agent |
| 7 类节点手动编辑 | llm/coze/http/dify/structured/db/rag 新增、绑定、关闭重开、删除 | 精确保存 inputParams、原始上游输出和连线，不发布 | 隔离，确定性；llm/structured/rag 另执行 Agent |

## 各轮结果

只统计选中项，文件筛选排除项不计为通过或待测。

| 轮次/原始报告 | 通过/选中 | 失败 | flaky/interrupted/skipped | 耗时 | 退出码 |
| --- | --- | --- | --- | --- | --- |
| [baseline](.e2e/variable-transfer-check-baseline-20261029/report.json) | 6 / 9 | 3 | 0 / 0 / 0 | 74.08s | 1 |
| [retest](.e2e/variable-transfer-check-retest-20261029/report.json) | 3 / 3 | 0 | 0 / 0 / 0 | 16.36s | 0 |
| [online](.e2e/variable-transfer-check-online-20261029/report.json) | 2 / 2 | 0 | 0 / 0 / 0 | 488.69s | 0 |
| [inputs-online](.e2e/variable-transfer-check-inputs-online-20261029/report.json) | 3 / 3 | 0 | 0 / 0 / 0 | 309.01s | 0 |

## 归因与调整

首轮 llm、structured、rag 在初始变量数量断言失败（预期 1，实际 2）。trace、screen-at-failure 和 nodeTypes.ts 共同确认：默认模板包含 `${arg1}`，当前优化正确自动补齐 arg1，而旧手动编辑用例未隔离此行为。仅修改 specs/ai-flow-inputs.e2e.ts 中的 fixture，清空这三类节点的默认模板，保留全部手动新增、绑定、关闭重开、删除、保存及连线断言；自动补齐由独立模板用例验证。定向确定性与在线复测均通过。没有修改业务代码。

在线模板来源选择分别耗时 160.29s 和 153.87s，最终断言通过；没有超时或重试，但这轮耗时不代表稳定性保证。

Agent 负责模板编辑、变量来源选择、删除和用例中 act 包裹的保存/开关面板。驱动负责隔离登录、初始化、刷新、精确 UI/DSL 断言；React 图片及末次保存由驱动执行，Vue 快速关闭编辑器的时序回归由驱动执行。

## 逐项状态

| 轮次 | 用例 | 状态 |
| --- | --- | --- |
| baseline | AI Flow llm：输入变量编辑、重开保留、删除与草稿协议 | failed |
| baseline | AI Flow coze：输入变量编辑、重开保留、删除与草稿协议 | passed |
| baseline | AI Flow http：输入变量编辑、重开保留、删除与草稿协议 | passed |
| baseline | AI Flow dify：输入变量编辑、重开保留、删除与草稿协议 | passed |
| baseline | AI Flow structured：输入变量编辑、重开保留、删除与草稿协议 | failed |
| baseline | AI Flow db：输入变量编辑、重开保留、删除与草稿协议 | passed |
| baseline | AI Flow rag：输入变量编辑、重开保留、删除与草稿协议 | failed |
| baseline | 模板输入：消息自动补齐、属性去重、来源绑定、移除引用后保存重开 | passed |
| baseline | 模板输入：复杂表达式不推断，图片固定输入保持且补齐新变量 | passed |
| retest | AI Flow llm：输入变量编辑、重开保留、删除与草稿协议 | passed |
| retest | AI Flow structured：输入变量编辑、重开保留、删除与草稿协议 | passed |
| retest | AI Flow rag：输入变量编辑、重开保留、删除与草稿协议 | passed |
| online | 模板输入：消息自动补齐、属性去重、来源绑定、移除引用后保存重开 | passed |
| online | 模板输入：复杂表达式不推断，图片固定输入保持且补齐新变量 | passed |
| inputs-online | AI Flow llm：输入变量编辑、重开保留、删除与草稿协议 | passed |
| inputs-online | AI Flow structured：输入变量编辑、重开保留、删除与草稿协议 | passed |
| inputs-online | AI Flow rag：输入变量编辑、重开保留、删除与草稿协议 | passed |

## 证据与限制

各轮目录保留 report.json、summary.md、runner.log，以及 results/ 下的 trace.md、截图；evidence/ 保留用例输出的请求/DSL。首轮失败证据未覆盖。确认的产品缺陷：本轮未发现。

未覆盖真实后端执行和持久化、发布、外部模型生成、多浏览器、深色/窄屏视觉验收、所有模板节点的逐一自动补齐。不能把隔离前端通过扩大为全链路通过。修改的测试文件 ESLint、Prettier 检查通过；git diff --check 通过。

## 复跑命令

从 pigx-ui-vue 根目录执行，使用新输出目录保留本轮证据：

```sh
pnpm --dir tests/agent-e2e test specs/ai-flow-template-inputs.e2e.ts specs/ai-flow-inputs.e2e.ts --trace on --output .e2e/variable-transfer-next-baseline
E2E_EVIDENCE_DIR=.e2e/variable-transfer-next-online/evidence pnpm --dir tests/agent-e2e test:ai specs/ai-flow-template-inputs.e2e.ts --no-cache --trace on --output .e2e/variable-transfer-next-online
E2E_EVIDENCE_DIR=.e2e/variable-transfer-next-inputs-online/evidence pnpm --dir tests/agent-e2e test:ai specs/ai-flow-inputs.e2e.ts --grep 'AI Flow (llm|structured|rag)：' --no-cache --trace on --output .e2e/variable-transfer-next-inputs-online
```
