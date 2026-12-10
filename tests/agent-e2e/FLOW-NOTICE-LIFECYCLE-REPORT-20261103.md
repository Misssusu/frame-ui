# 流程任务处理后的铃铛提醒：测试报告

后续已补做真实联调，结果及发现的超时提醒缺陷见 [真实联调报告](./FLOW-NOTICE-LIFECYCLE-LIVE-REPORT-20261103.md)。以下保留此前隔离轮记录。

日期：2026-11-03（Asia/Shanghai）。本轮仅测试，未修改生产代码、未提交或部署。

## 环境与边界

- 前端：`/Users/lengleng/work/dev1227/pigx-ui-vue`，`ai-dev-next`，HEAD `44bf802101da9b86b4cb3d4052e1538b15d2213b`，含原有未提交的通知联动改动。
- 后端：`/Users/lengleng/work/dev1227/pigx`，`ai-dev-next`，包含本次通知生命周期实现及其他已有改动；未还原或覆盖。
- 页面：`http://127.0.0.1:8888/#/flow/task/pending`。按 workspace 指令执行 `startup --frontend`，未启动后端、未生产构建。
- Node 22.22.3；`e2e 0.21.3`、`@e2e-dev/web 0.15.3`；Chromium 156.0.8078.4。
- 在线模型：沿用测试包 `gpt-6.1-sol`、reasoningEffort=max、serviceTier=priority。授权和模型列表可用。
- 浏览器使用独立上下文、虚构用户和业务数据，只拦截目标源站 `/api/**`，未知业务 API 返回 501 并使断言失败。没有使用真实登录态、没有写入真实业务数据库。
- 页面测试中的“后端处理完成即移除消息”由 fixture 模拟，只验证请求协议、刷新事件及界面状态；真实后端持久化行为由 Java 测试覆盖，不等于真实前后端联调通过。

## 覆盖

| 场景 | 界面与请求断言 | 类型 | 结果 |
| --- | --- | --- | --- |
| 不点击铃铛，从待办表格处理 A | 请求 task-A、审核条件和表单金额正确；4 秒内发起消息刷新；A 的待办/催办/超时三条消息消失；B 的消息与红点保留 | 隔离页面 | 确定性复测通过、在线首轮通过 |
| 随后手动处理 B | 仅再提交一次 task-B；任务全部完成后红点消失；全程没有标已读请求或手动删除请求 | 同一主路径 | 确定性复测通过、在线首轮通过 |
| 审批接口返回失败 | 只提交一次；A 仍在待办列表；4 条消息和红点全部保留，无删除或标已读请求 | 隔离页面失败路径 | 确定性复测通过、在线首轮通过 |
| 完成、删除/撤回、转办事件 | 原接收人通知进入删除状态、其他任务和租户保留；转办时当前接收人通知保留 | 后端 H2/MyBatis 测试，远程消息服务 mock | 3 个参数化案例通过 |
| 删除失败、失效 READY 重试 | 保留重试状态、重试后取消；不重新发送失效任务通知 | 后端测试 | 1 项通过 |
| 消息接收人删除与发送去重 | 删除条件包含业务任务、事件键、接收人；沿用消息发送去重回归 | 后端既有测试 | 2 项通过 |

## 执行记录

| 轮次 | 通过 | 失败 | 未执行/跳过 | flaky / interrupted | 耗时 | 退出码 | 证据目录 |
| --- | ---: | ---: | ---: | --- | --- | ---: | --- |
| Java 定向测试 | 6 | 0 | 0 | 无重试 | 10.766s | 0 | `.e2e/notice-lifecycle-unit-20261103/maven.log` |
| 确定性首轮 | 0 | 2 | 0 | 0 / 0 | 1.07s | 3 | `.e2e/notice-lifecycle-baseline-20261103` |
| 确定性第二轮 | 0 | 2 | 0 | 0 / 0 | 6.49s | 1 | `.e2e/notice-lifecycle-baseline-r2-20261103` |
| 确定性定向复测 | 2 | 0 | 0 | 0 / 0 | 7.71s | 0 | `.e2e/notice-lifecycle-baseline-r3-20261103` |
| 在线 Agent 首轮 | 2 | 0 | 0 | 0 / 0 | 54.56s | 0 | `.e2e/notice-lifecycle-online-20261103` |

每轮浏览器仅选择本功能的 2 条用例；runner 发现的其他用例被过滤，不属于本轮覆盖。已核对 report.json 的 selected/attempts，均未自动重试。不能把确定性第三轮通过描述为确定性首轮通过。

在线首轮共有 6 次 agent.act、15 次实际模型调用，88,996 tokens。使用 `--no-cache`，没有动作回放；报告的 28,160 cached tokens 是供应方输入缓存，不是框架动作缓存。
Agent 操作范围：从待办列表打开指定任务、打开审核确认框、确认提交。打开铃铛检查列表、断言红点、请求参数与次数、截图由确定性驱动负责。

## 失败归因与调整

1. 首轮：APP_UNREACHABLE / ERR_CONNECTION_REFUSED。启动命令曾显示 ready，但命令会话结束后端口已无监听。后续在保持打开的终端会话中执行相同的 `startup --frontend`，服务稳定后复测；未改启动脚本，不能据此断言脚本本身有缺陷。
2. 第二轮：LOCATOR_AMBIGUOUS，fixture 的表单默认按钮和抽屉底部按钮都叫“提交”。读取 trace 的页面树后，将测试定位限定为抽屉 footer，并将 Agent 指令明确为与“拒绝”“转办”并排的提交按钮。只修测试定位，未改产品界面。
3. 修正后确定性 2 项、在线 Agent 2 项通过。本轮没有确认新的产品缺陷。单轮在线通过不代表长期稳定性已验证。

## 未覆盖与副作用

- 没有实际连接 Flowable/upms 完成审批，也没有验证远程服务故障下的真实网络重试、跨进程事务或真实多用户并发；Java 测试只覆盖明确列出的路径。
- 转办、撤回/取消的页面按钮，以及跨页面 15 秒轮询没有新增在线用例；本轮分别由后端测试或既有逻辑支持，不能宣称已做页面验收。
- 没有清理此前统计的历史 5 条失效消息；没有恢复被移除的独立 Docker 测试环境。
- 所有本轮业务数据仅存在于隔离 fixture，随浏览器上下文销毁，无真实业务数据清理需求。前端开发服务由本轮启动，未启动/重启后端。

## 文件与静态检查

新增测试：`specs/flow-notice-lifecycle.e2e.ts`，复用 `support/flow-version.ts`；未复制框架、未升级依赖。
该测试文件 ESLint、Prettier --check 通过；前后端 git diff --check 通过。生产代码已有改动保持原样。

## 复跑命令

前置：在 `/Users/lengleng/work/dev1227` 按 `.agents/LOCAL-RUN.md` 使用 `startup --frontend`，确认 `8888` 可达并保持开发服务稳定。已运行时直接复用。

```bash
cd /Users/lengleng/work/dev1227/pigx
mvn -pl pigx-flow/pigx-flow-biz,pigx-upms/pigx-upms-biz -am test -DskipTests=false -Dtest=FlowNoticeLifecycleTests,SysMessageDeletionTests,SysMessageNoticeTests -Dsurefire.failIfNoSpecifiedTests=false -Dspring-javaformat.skip=true -Dcheckstyle.skip=true

cd /Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e
E2E_EVIDENCE_DIR=.e2e/notice-lifecycle-rerun/evidence pnpm test specs/flow-notice-lifecycle.e2e.ts --output .e2e/notice-lifecycle-rerun --action-timeout 8000
E2E_EVIDENCE_DIR=.e2e/notice-lifecycle-online-rerun/evidence pnpm test:ai specs/flow-notice-lifecycle.e2e.ts --no-cache --output .e2e/notice-lifecycle-online-rerun --action-timeout 8000
```

再次执行时使用新的输出目录，保留本轮失败 trace、请求证据及在线报告。
