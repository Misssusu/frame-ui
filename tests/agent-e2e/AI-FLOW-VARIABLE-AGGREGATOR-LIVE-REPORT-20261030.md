# 变量聚合真实后端联调报告

2026-10-30，Asia/Shanghai。在线验收 19:49:38 开始，耗时 26.86 秒。

## 验收结论

本次要求的三项行为通过：多分支激活按端口顺序取值；激活分支没有字段来源时返回显式 null；聚合后的文本节点和结束节点各执行一次。确定性复测通过 1 条用例（2 个场景），在线 Agent 首轮通过同一条用例（2 个场景）。这不代表 SSE 事件完整性全部通过：排查期间观察到两次并行上游节点完成事件缺失，保留为未修复问题。

真实页面 `http://127.0.0.1:8888/#/aiFlow/process/2116134481826385921`，Vue 通过现有代理访问本地后端 `9999`。真实登录、真实新增草稿、真实详情回读、真实 `/api/admin/aiFlow/execute/stream` 请求；没有业务 API mock。两项目分支均为 `ai-dev-next`，保留原有未提交改动。

框架 e2e 0.21.3 / @e2e-dev/web 0.15.3，Chromium 1440×1000。在线模型 chatgpt.responses/gpt-6.1-sol，沿用 max/priority 配置；6 次模型调用，27.5k tokens。`--no-cache` 禁止动作回放，约 7% 为供应商输入 token 缓存。Agent 负责打开试运行面板及每个场景点击一次发送；登录、草稿准备、填入场景值和证据断言由确定性驱动执行。

## 场景与精确结果

流程为 start → branch → alpha/beta/gamma → aggregate → after → finish。端口 0/1/2 分别输出 PORT_ZERO/PORT_ONE/PORT_TWO。chosen 的 sources 刻意按 1、0 顺序存储；onlyZero 只配置端口 0；inactive 只配置端口 2。

| 场景 | 真实 Switch 输出 indexes | 聚合 output.result | after / finish |
| --- | --- | --- | --- |
| multi | `[1,0]` | `{"chosen":"PORT_ZERO","onlyZero":"PORT_ZERO","inactive":null}` | 各 1 条 NODE_DONE，最终 nodes 各 1 项 |
| single | `[1]` | `{"chosen":"PORT_ONE","onlyZero":null,"inactive":null}` | 各 1 条 NODE_DONE，最终 nodes 各 1 项 |

每次恰有 1 个执行 HTTP 请求、1 个 FLOW_DONE、0 个 ERROR；aggregate 本身也恰有 1 个完成事件和执行节点记录。gamma 两次均未执行。断言核对字段存在且值为 null，而非仅检查界面空白。after 输出分别为 `AFTER_ONCE:PORT_ZERO`、`AFTER_ONCE:PORT_ONE`，页面实际展示这两条回复，截图已查看。

主要证据：[在线原始 SSE、请求、计数和断言结果](.e2e/aggregate-live-online-evidence/result.json)、[在线运行报告](.e2e/aggregate-live-online/summary.md)、[确定性复测证据](.e2e/aggregate-live-baseline-final-evidence/result.json)。截图在对应输出目录的 `results/ai-flow-variable-aggregator-4d83d023590c4c4f/attempt-1/screenshots/` 下。登录使用 credentials Secret，trace/video 关闭，仅保存测试流程截图和经过选择的业务响应。

## 首轮失败与处理

| 轮次 | 通过/失败 | 退出码 | 耗时 | 原因或结果 |
| --- | --- | --- | --- | --- |
| aggregate-live-baseline | 0/1 | 1 | 0.952s | 测试在 app.open 前获取 page，尚未创建数据；已修正初始化顺序 |
| aggregate-live-baseline-r2 | 0/1 | 1 | 65.94s | 已创建草稿；执行请求无 SSE 响应，60 秒断言超时，single 未运行 |
| aggregate-live-diagnostic | 0/1 | 1 | 3.80s | 复用草稿执行阻塞接口，暴露运行态 NoSuchMethodError；此轮仅诊断，不计场景验收 |
| aggregate-live-restarted | 0/1 | 1 | 5.80s | multi 聚合值和下游单次断言通过，上游 alpha 完成事件缺失导致额外断言失败；single 未运行 |
| aggregate-live-baseline-final | 1/0 | 0 | 6.39s | 两场景通过；上游执行依据最终 nodes，仍记录所有事件次数 |
| aggregate-live-online | 1/0 | 0 | 26.86s | 两场景在线首轮通过；本轮全部实际执行节点均收到 NODE_DONE |

全部轮次 retries=0、每条只有 1 次 attempt，无 flaky、interrupted 或框架 skipped。前几轮提前失败导致未到达的 single 场景没有被计为通过。每轮报告保存在 `.e2e/<轮次>/`，证据独立保留，没有覆盖失败记录。

运行态问题：旧进程 PID 94823 在阻塞执行接口报 `NoSuchMethodError: AiVariableAggregatorNode$Mapping.resolveSources()`，调用点为 `FlowCompiler.collectMidReferencedNodeIds`。初始 SSE 路径没有返回错误事件；源码只捕获 Exception，无法捕获该 LinkageError。通过 IDEA MCP 严格执行 Stop → 进程退出及 9999 释放 → Start → 验证，得到 PID 17132 监听 9999。重启后此异常消失，没有修改产品代码。

## 未修复的附带问题

并行上游节点完成事件有缺失：重启后的第一轮最终 nodes 中 alpha 有 1 条，但对应 NODE_DONE 为 0；下一轮 beta 出现同样情况。最终聚合值正确，after、finish 事件与节点记录均为 1。在线轮次事件齐全，不能据此判定该问题消失。

证据分别位于 `.e2e/aggregate-live-restarted-evidence/result.json` 和 `.e2e/aggregate-live-baseline-final-evidence/result.json`。源码 `SseFlowOutputSink.nodeDone` 使用 `sink.tryEmitNext(event)` 且未检查返回状态；这提示并发发送值得继续诊断，但本次未捕获 emit 返回值，不能确认具体丢失原因。未修改源码或扩大到 SSE 修复。

## 数据与环境副作用

仅创建 1 份草稿：名称 `E2E聚合-1793360747654`，ID `2116134481826385921`。enabled=0，visibleUsers 只包含本次登录用户，未发布。所有后续轮次复用该草稿，未修改或删除用户既有流程。草稿和运行产生的服务日志保留供复核，未执行删除清理。后端最终保持新进程 17132 运行。

## 复跑

从 `pigx-ui-vue` 运行。以下命令复用本次草稿；不传 E2E_LIVE_FLOW_ID 时会创建一份新的当前用户私有草稿。输出目录使用新名称避免覆盖证据：

```sh
E2E_LIVE_FLOW_ID=2116134481826385921 E2E_EVIDENCE_DIR=.e2e/aggregate-live-next-baseline-evidence pnpm --dir tests/agent-e2e test --config aggregate-live.config.ts --output .e2e/aggregate-live-next-baseline
E2E_LIVE_FLOW_ID=2116134481826385921 E2E_EVIDENCE_DIR=.e2e/aggregate-live-next-online-evidence pnpm --dir tests/agent-e2e test:ai --config aggregate-live.config.ts --no-cache --output .e2e/aggregate-live-next-online
```

新增 `aggregate-live.config.ts` 和 `live/ai-flow-variable-aggregator.e2e.ts`，默认隔离套件不包含该入口。测试文件 ESLint、Prettier 通过；Vue 与后端仓库 `git diff --check` 通过。未运行生产构建，未改业务代码。未覆盖压力并发、重复运行稳定性、Question 分类及其他浏览器。
