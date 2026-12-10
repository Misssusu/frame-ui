# NODE_DONE 并发丢失修复与真实联调

日期：2026-10-30（Asia/Shanghai）。

## 结论与改动

根因已直接捕获：并行分支同时调用 `SseFlowOutputSink.nodeDone`，Reactor 3.8.8 的 `SinkManySerialized.tryEmitNext` 对竞争写入返回 `FAIL_NON_SERIALIZED`；原实现忽略返回值，因此执行记录存在而 NODE_DONE 缺失。

最小回归通过两个线程调用真实发送器：第一条事件正在投递时，第二线程发送节点事件。修复前期望 `[NODE_DONE, NODE_DONE, FLOW_DONE]`，实际只有 `[NODE_DONE, FLOW_DONE]`。临时诊断打印得到 `beta FAIL_NON_SERIALIZED`、`alpha OK`。完成信号在两个发送任务返回后才发送，且直接订阅后端 Flux，不涉及前端，排除了提前完成和浏览器解析。

业务修复只涉及 `SseFlowOutputSink.java`：给 chunk、thinking、nodeDone、error、complete 共五个发送入口增加同一实例上的 synchronized，覆盖普通事件及终止信号的并发竞争。锁只作用于本次流程的事件发送器，不串行化整个分支计算，也不改聚合取值或拓扑。未增加重试、自旋或第二套消息队列。

新增 `SseFlowOutputSinkTests.java` 一条并发主路径回归；真实联调用例恢复上游严格事件计数，并将 start、branch 纳入检查。新增可选 `E2E_AGGREGATE_ROUNDS`（1–20）用于重复运行。临时诊断输出已删除。

## 验证结果

- 后端：新增回归及原有三组变量聚合测试共 **22 条通过、0 失败、0 跳过**。
- 真实后端重复执行：10 轮 multi/single，共 **20 次执行通过**，核对 **130 条 NODE_DONE**，无缺失或重复；after、finish 每次均为 1 条完成事件和 1 条执行记录。
- 调整取证后的确定性复测：1 条用例、2 个场景通过。
- 在线 Agent：前两轮因浏览器取证失败；调整测试采集方式后，第三轮 **1 条用例、2 个场景通过**，6 次模型调用，19.86 秒。使用 `--no-cache`，未使用动作回放；约 14% 为供应商输入 token 缓存。

| 场景 | Switch indexes | 聚合结果 | 事件要求 |
| --- | --- | --- | --- |
| multi | `[1,0]` | chosen=PORT_ZERO，onlyZero=PORT_ZERO，inactive=null | start、branch、alpha、beta、aggregate、after、finish 各 1 条，gamma=0 |
| single | `[1]` | chosen=PORT_ONE，onlyZero=null，inactive=null | start、branch、beta、aggregate、after、finish 各 1 条，alpha/gamma=0 |

两场景每次均为 1 个真实执行请求、1 个 FLOW_DONE、0 个 ERROR。所有预期执行节点的最终 nodes 数量也逐个断言为 1。页面回复分别为 AFTER_ONCE:PORT_ZERO、AFTER_ONCE:PORT_ONE。

## 各轮证据与失败保留

| 轮次 | 通过/失败（用例） | 退出码 | 耗时 | 说明 |
| --- | --- | --- | --- | --- |
| node-done-before | 1/0 | 0 | 5.96s | 修复前真实单轮未触发间歇竞争；不能据此排除缺陷 |
| 后端最小回归 before | 0/1 | 1 | 7.287s | 捕获实际缺失；probe 再次复现并取得 FAIL_NON_SERIALIZED |
| 后端 fixed | 22/0 | 0 | 13.370s | 一条新回归加原有 21 条 |
| node-done-fixed-repeat | 1/0 | 0 | 23.82s | 20 次真实执行，原 CDP 取证方式 |
| node-done-fixed-online | 0/1 | 1 | 79.59s | multi 页面成功；CDP Network.getResponseBody 不可用，无法完成事件断言，single 未运行 |
| node-done-fixed-online-r2 | 0/1 | 1 | 202.14s | 相同取证失败，single 未运行；含首个 Agent 操作耗时 129 秒 |
| node-done-capture-baseline | 0/1 | 1 | 65.25s | 响应副本整体读取遇到页面主动中止的 AbortError，single 未运行 |
| node-done-capture-baseline-r2 | 1/0 | 0 | 6.24s | 改为逐段读取 SSE，两场景通过 |
| node-done-fixed-online-r3 | 1/0 | 0 | 19.86s | 关闭动作缓存的在线复测，两场景通过 |

每轮独立目录，retries=0，各选中用例只有一个 attempt，框架无 flaky、interrupted 或 skipped。跨轮存在取证不稳定及修正，不将复测通过表述为在线首轮通过。

证据：

- [后端修复前失败摘要](.e2e/node-done-diagnosis/before.txt)
- [实际发送失败状态](.e2e/node-done-diagnosis/probe.txt)
- [后端 22 条测试通过摘要](.e2e/node-done-diagnosis/fixed.txt)
- [20 次真实执行原始 SSE 和计数](.e2e/node-done-fixed-repeat-evidence/result.json)
- [在线复测原始 SSE 和计数](.e2e/node-done-fixed-online-r3-evidence/result.json)
- [在线复测运行报告](.e2e/node-done-fixed-online-r3/summary.md)

其他轮次的 summary.md、report.json 位于 `.e2e/<轮次>/`，请求与原始响应位于 `.e2e/<轮次>-evidence/result.json`。

取证调整仅在测试中包装 window.fetch，调用原始 fetch 并读取 response.clone()，把原 response 原样返回页面；没有路由拦截或固定响应，不修改请求、响应内容或业务完成逻辑。按原始字节逐段累积 SSE，收到 FLOW_DONE/ERROR 后结束采集，避免应用主动 abort 后整段读取失败。最终断言基于真实网络事件，而非页面自身加工后的节点列表。浏览器 CDP 失效的具体触发原因未进一步定位，前两轮失败如实保留。

## 环境与副作用

Vue 为 `http://127.0.0.1:8888`，真实后端 `9999`。通过 IDEA MCP 执行 Stop（17132）→ 确认进程及端口释放 → Start → 确认新 Java PID 18262 监听 9999，加载修复。后端保持运行。

沿用原草稿 `2116134481826385921`（E2E聚合-1793360747654），未新建、未发布、未删除流程；仅增加执行及服务日志。账号使用现有 credentials，trace/video 关闭。模型 gpt-6.1-sol，沿用 max/priority。Agent 负责打开试运行与发送；登录、填入场景、响应读取和断言为确定性驱动。

两仓原有工作树和暂存修改均保留，未提交、未还原。新增/修改测试的 ESLint、Prettier 检查通过；两仓 `git diff --check` 通过，Vue 暂存区 `git diff --cached --check` 通过。未生产构建、未升级依赖。未压测慢消费者或大规模分支吞吐；本次验证针对两个分支并发的事件完整性。

## 复跑命令

后端仓库 `pigx`：

```sh
mvn -o test -pl pigx-aigc/pigx-aigc-biz -DskipTests=false -Dtest='SseFlowOutputSinkTests,VariableAggregatorNodeCmpTests,AiFlowChainBuilderVariableAggregatorTests,AiVariableAggregatorExecutionTests' -Dsurefire.failIfNoSpecifiedTests=false
```

前端仓库 `pigx-ui-vue`，使用新输出目录保留历史证据：

```sh
E2E_LIVE_FLOW_ID=2116134481826385921 E2E_AGGREGATE_ROUNDS=10 E2E_EVIDENCE_DIR=.e2e/node-done-next-repeat-evidence pnpm --dir tests/agent-e2e test --config aggregate-live.config.ts --output .e2e/node-done-next-repeat
E2E_LIVE_FLOW_ID=2116134481826385921 E2E_EVIDENCE_DIR=.e2e/node-done-next-online-evidence pnpm --dir tests/agent-e2e test:ai --config aggregate-live.config.ts --no-cache --output .e2e/node-done-next-online
```
