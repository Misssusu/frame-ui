# 流程通知生命周期：真实后端联调

> 后续已按最小范围修复超时提醒发起失败。以下为修复前联调记录；最新修复与复验结果见文末。

日期：2026-11-03。补充此前隔离接口报告。本轮只新增真实测试入口和证据，未修改生产代码，未提交、部署或修改数据库结构。

## 环境与操作边界

- 前端 `/Users/lengleng/work/dev1227/pigx-ui-vue`，`ai-dev-next`，HEAD `44bf802101da9b86b4cb3d4052e1538b15d2213b`，含此前通知刷新改动。
- 后端 `/Users/lengleng/work/dev1227/pigx`，`ai-dev-next`，HEAD `4a7eb6f319de272bcb46577a15c1aed21c6b6d93`，含此前通知删除改动及其他已有改动。
- 页面 `http://127.0.0.1:8888/#/flow/task/pending`；单体后端 `9999/admin`。通过 IDEA MCP 执行 Stop，确认旧进程和端口退出，再 Start。新 PID `70885`，日志 18:08:54 显示启动成功，IDEA MCP 核实同一 Java 进程监听 `9999`。
- 数据库 `127.0.0.1:3306/pigxx_boot`，通过 local-dev-env 配置进行只读核验。本轮业务写入均通过真实接口，无业务 API mock，无直接 SQL 写入。
- 使用既有真实账号。凭据由框架 Secret 填写，未写入报告或交给模型。trace/video 关闭，保留限定业务 ID、响应码、截图和只读数据库证据。
- 框架沿用 `e2e 0.21.3` / `@e2e-dev/web 0.15.3`，未升级依赖。在线模型沿用 `gpt-6.1-sol`，使用 `--no-cache`。

## 覆盖与结论

| 场景 | 实际断言 | 结果 |
| --- | --- | --- |
| 从待办页手动处理 A，不点击通知跳转 | 真实 completeTask 成功；A 从待办表格消失；A 的待办和催办消息在不限定 readFlag 的个人列表中消失 | 确定性复测、在线首轮通过 |
| 保留 B | A 办结后 B 仍未读，铃铛浮层显示 B，红点保留 | 确定性复测、在线首轮通过 |
| 随后处理 B | B 的接收记录也消失；没有调用标已读或个人删除接口 | 确定性复测、在线首轮通过 |
| 刷新时序 | 审批完成响应后 4 秒内收到 UI 消息查询响应；r5 实测 8ms / 16ms | 确定性复测、在线首轮通过 |
| 数据库实际删除 | 接收关系 read_flag=0、del_flag=1；flow_notice=CANCELLED；历史任务 END_TIME_ 非空 | r3/r5/在线轮只读核验通过 |
| 超时提醒 | reminderMinutes=1 的审批流程发起失败，未进入审批删除阶段 | 确认产品缺陷，未通过 |

这里的“删除”沿用当前实现：软删除个人消息接收关系，消息正文保留。没有用“标已读”冒充删除。全局红点可能因用户原有未读消息或失败轮遗留待办而存在，本轮没有清理用户原有消息。

## 失败归因

1. 首轮、r2：实际创建了流程定义，但启动含超时提醒的流程失败。r2 增加了接口名称和错误消息取证。数据库表 `flow_notice.user_id` 必填且无默认值；超时提醒到期前业务代码设为空串；单体配置 `insert-strategy: not_empty` 将该字段省略，实际 INSERT 不含 user_id，MySQL 返回 `Field 'user_id' doesn't have a default value`。源码及运行 SQL 均支持此原因。未在本轮测试任务中扩大修改范围。
2. r3：将主路径限定为无超时设置的待办/催办，真实审批删除链路通过。超时问题并未修复，不能据此称全部通知类型通过。
3. r4：补充 UI 刷新时序断言时，测试错误地只记录带 size=1/5 的查询；实际红点查询不带 size，导致漏采并失败。A 实际已完成和删除，B 尚未办理。r5 修正为记录无 size/size=5 的 UI 查询，排除测试自身 size=1000 的读回请求，完整复测通过。

超时缺陷源码：

- `/Users/lengleng/work/dev1227/pigx/pigx-flow/pigx-flow-biz/src/main/java/com/pig4cloud/pigx/flow/service/impl/FlowNoticeServiceImpl.java`：创建超时提醒使用空串 userId。
- `/Users/lengleng/work/dev1227/pigx/pigx-flow/pigx-flow-api/src/main/java/com/pig4cloud/pigx/flow/entity/FlowNotice.java`：userId 没有覆盖字段写入策略。
- `/Users/lengleng/work/dev1227/pigx/pigx-boot/src/main/resources/application.yml:72`：insert-strategy 为 not_empty。
- 后端错误摘录：`.e2e/notice-live-baseline-r2-20261103/evidence/backend-error-excerpt.log`。

## 边界与副作用

- 新建流程定义和实例均以“通知验收”命名，ID 见下方执行清单；保留记录用于复核，未删除流程定义、历史任务或消息正文。
- 首轮/r2 各留一个流程定义，发起事务失败；r4 留一个未办测试任务 B 及其未读通知。其余成功轮的 A/B 均通过正常审批完成。
- 没有清理此前独立 dev 环境中的 5 条历史失效通知，也没有重建被移除的测试容器。
- 未真实验证转办、撤回、网络删除失败重试、跨用户并发及跨页 15 秒轮询；此前 Java 测试结果不能替代这些路径的真实联调。
- 本轮没有重跑 Java 单元测试；此前 6 项通过仍属于上一轮记录。未进行生产构建。

## 复跑

服务已运行时直接复用；否则按 workspace `.agents/LOCAL-RUN.md` 操作。每次运行使用新输出目录，并会创建新测试流程和实例。

```bash
cd /Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e
E2E_EVIDENCE_DIR=.e2e/notice-live-rerun/evidence pnpm test --config flow-notice-live.config.ts --output .e2e/notice-live-rerun --action-timeout 10000
E2E_EVIDENCE_DIR=.e2e/notice-live-online-rerun/evidence pnpm test:ai --config flow-notice-live.config.ts --no-cache --output .e2e/notice-live-online-rerun --action-timeout 10000
# 复现超时提醒发起失败：在确定性命令前设置 E2E_NOTICE_OVERDUE=1，使用独立输出目录。
```

新增 `flow-notice-live.config.ts` 与 `live/flow-notice-lifecycle.e2e.ts`，默认 specs 隔离套件不会扫描真实入口。ESLint、Prettier --check 和前后端 git diff --check 通过。

## 各轮执行结果

| 输出目录（.e2e 下） | 通过 | 失败 | 跳过 | flaky/interrupted | 退出码 |
| --- | ---: | ---: | ---: | --- | ---: |
| notice-live-baseline-20261103 | 0 | 1 | 0 | 0/0 | 1 |
| notice-live-baseline-r2-20261103 | 0 | 1 | 0 | 0/0 | 1 |
| notice-live-baseline-r3-20261103 | 1 | 0 | 0 | 0/0 | 0 |
| notice-live-baseline-r4-20261103 | 0 | 1 | 0 | 0/0 | 1 |
| notice-live-baseline-r5-20261103 | 1 | 0 | 0 | 0/0 | 0 |
| notice-live-online-20261103 | 1 | 0 | 0 | 0/0 | 0 |

各轮均为 1 条主路径用例，retries=0。首轮/r2/r4 失败记录保留，不能称单轮全部通过。耗时依次为 4.09s、3.35s、45.65s、30.79s、46.36s、82.53s（最后为在线轮）。

在线首轮 1 条通过，4 次 agent.act、12 次模型调用；关闭动作回放。创建流程、发起、催办及数据读回由确定性驱动调用真实 API；Agent 负责从待办表格打开任务、提交和确认审批；铃铛检查与断言由驱动完成。

## 本轮数据清单

| 轮次 | 名称 | flowId | instance | taskId |
| --- | --- | --- | --- | --- |
| 首轮 | 通知验收0716013A | P20261103SXVWX | 发起失败 | 无 |
| r2 | 通知验收0747594A | P20261103Z1XMJ | 发起失败 | 无 |
| notice-live-baseline-r3-20261103 | 通知验收0793276A | P20261103NT3YW | 2f6ab4f5-d76f-11f1-84ed-8e47fffe9ae9 | 2f790cec-d76f-11f1-84ed-8e47fffe9ae9 |
| notice-live-baseline-r3-20261103 | 通知验收0793276B | P20261103DXOSG | 2fa23fe5-d76f-11f1-84ed-8e47fffe9ae9 | 2faaf28c-d76f-11f1-84ed-8e47fffe9ae9 |
| notice-live-baseline-r4-20261103 | 通知验收0870510A | P20261103OR19C | 5d3e1fcb-d76f-11f1-84ed-8e47fffe9ae9 | 5d476eb2-d76f-11f1-84ed-8e47fffe9ae9 |
| notice-live-baseline-r4-20261103 | 通知验收0870510B | P20261103VZBBM | 5d5d8edb-d76f-11f1-84ed-8e47fffe9ae9 | 5d672ae2-d76f-11f1-84ed-8e47fffe9ae9 |
| notice-live-baseline-r5-20261103 | 通知验收0915127A | P20261103RNZ1W | 77cd975f-d76f-11f1-84ed-8e47fffe9ae9 | 77e7d636-d76f-11f1-84ed-8e47fffe9ae9 |
| notice-live-baseline-r5-20261103 | 通知验收0915127B | P20261103VK4QQ | 78045eff-d76f-11f1-84ed-8e47fffe9ae9 | 780e4a26-d76f-11f1-84ed-8e47fffe9ae9 |
| notice-live-online-20261103 | 通知验收0967388A | P202611038OCRV | 96fa65f7-d76f-11f1-84ed-8e47fffe9ae9 | 970848be-d76f-11f1-84ed-8e47fffe9ae9 |
| notice-live-online-20261103 | 通知验收0967388B | P202611038LAH0 | 972852f7-d76f-11f1-84ed-8e47fffe9ae9 | 9735c08e-d76f-11f1-84ed-8e47fffe9ae9 |

共保留 10 个测试流程定义、8 个测试流程实例，其中 7 个已完成；r4 的 B（taskId `5d672ae2-d76f-11f1-84ed-8e47fffe9ae9`）仍为待办，其未读通知也保留。没有删除任何用户原有数据。每轮 evidence/result.json 保存消息 ID 和各阶段断言；成功轮的 database-after.tsv 保存真实数据库结果。

## 后续修复：超时提醒空接收人插入失败

用户授权最小修复后，仅给 `FlowNotice.userId` 增加 `@TableField(insertStrategy = FieldStrategy.NOT_NULL)`，允许插入业务约定的空字符串；不修改全局 NOT_EMPTY 策略、数据库结构、调度或分配逻辑。同步到 `ai-dev-next` 和 `dev` 工作树，未提交。

在既有 `FlowNoticeLifecycleTests` 中新增 1 个回归用例：模拟全局 NOT_EMPTY 和 user_id NOT NULL，保存空接收人的 PENDING 超时提醒并读回空串。修复前 5 项中该新增项报 NOT NULL 错误（其余 4 项通过）；修复后 ai-dev-next 的通知定向测试 7 项通过，dev 的生命周期测试 5 项通过，均无跳过。日志保存在 `.e2e/notice-overdue-fix-unit-20261103/`。

通过 IDEA MCP 按 Stop → 确认退出与端口释放 → Start 重启；旧 PID 70885，新 PID 75682，18:21:51 启动成功且监听 9999。

真实复验使用既有入口，设置 `E2E_NOTICE_OVERDUE=1`，未修改测试逻辑、未拦截接口：

- 确定性首轮 1 条通过，105.82s，退出码 0，无重试/跳过；输出 `.e2e/notice-overdue-fixed-baseline-20261103`。
- `database-pending.tsv` 确认流程发起成功、OVERDUE=PENDING、user_id 长度为 0。
- 等待真实 1 分钟提醒与定时扫描后，待办/催办/超时三类提醒均已投递。手动审批后，A 的三类消息接收记录均 del_flag=1/read_flag=0，通知事件 CANCELLED，B 保留；随后正常审批 B。`database-after.tsv` 保存实际结果。
- 此轮新增流程 `P20261103DDBYK`（A）与 `P20261103M9SVA`（B），实例与任务 ID 见 evidence/result.json，两者均正常完成，保留历史用于核对。

修复文件、回归测试两工作树逐字一致，git diff --check 通过。没有恢复其他已有修改或清理旧轮测试数据。

在线 Agent 修复后首轮 1 条通过，179.37s，退出码 0，4 次 agent.act、13 次模型调用，无重试/跳过/flaky/interrupted；`--no-cache` 禁用动作回放。输出 `.e2e/notice-overdue-fixed-online-20261103`。真实创建、到期、投递、手动审批和铃铛/数据库清理断言全部通过。新增流程 `P20261103PHQ2E`、`P20261103QMMCA` 均已正常完成；保留 2 个定义及实例历史，无本轮待办遗留。数据库再次确认三类消息接收关系 del_flag=1/read_flag=0。

修复后两轮共保留 4 个定义与 4 个已完成实例；修复前 r4 遗留的 B 仍未操作。

复跑含超时路径：沿用上文命令并添加 `E2E_NOTICE_OVERDUE=1`，为每轮指定新的输出目录。
