# Vue 任务管理测试与修复（2026-11-16）

## 环境和范围

- 工作区：`/Users/lengleng/orca/workspaces/dev1227/b-scheduler`，分支 `codex/b-scheduler`。
- 页面：`http://127.0.0.1:8888/#/tools/job-manage/index`；真实后端：`http://127.0.0.1:9999/admin`，服务 `pigx-boot`。
- e2e 0.21.3、@e2e-dev/web 0.15.3、Chromium。在线 Agent 使用 `chatgpt.responses/gpt-6.1-sol`，`--no-cache`，不使用动作回放；供应方输入缓存与动作回放无关。
- 真实联调不 mock 业务 API；每条用例创建独立 `AgentE2E-Job-<timestamp>-<scenario>` 数据，只清理本用例任务和日志。登录和后台断言由驱动完成，标注的交互步骤由 Agent 操作。
- 本轮未启动微服务隔离环境，未重跑 React 管理端，也不代表完成各数据库实机兼容认证。

## 发现和修复

1. **时间显示 Invalid Date**：后端 `PigxLongModule` 将 Long 序列化为字符串，任务页和日志页原来直接 `new Date(value)`。参考现有页面，改用 `/@/utils/formatTime` 的 `parseTime`，统一处理下次执行、开始、计划和结束时间，空值保留 `—`。
2. **分页控件未显示**：真实响应 `total` 是字符串 `"21"`，直接传给 Element Plus 分页时不满足数字参数要求。参考已有页面，将任务和日志列表的总数转换为数字。
3. 同步 `src/types/job.ts` 的时间、耗时和总数类型为 `number | string`，保留原空值语义。
4. 修正现有测试：执行完成后先刷新任务列表再删除；无效租户头按项目已有过滤器校验 HTTP 426 及错误中的租户 ID。

未改公共时间工具、后端序列化、接口协议和其他页面。

## 覆盖与证据

| 场景 | 边界 | 预期及验证 |
| --- | --- | --- |
| 新增、编辑、启停、手动执行 | 真实 | 新建暂停、参数持久化、调度状态与时间、MANUAL 成功日志 |
| 详情、取消删除、历史与清理 | 真实 | 时间有效、业务日志可见、取消无删除、删任务保留历史、删除已结束日志 |
| 七段 Cron、租户头 | 真实 | 非法 Cron 不落库、修正后成功、无效租户返回 426 且不泄露数据 |
| 21 条任务分页 | 真实 | 第 1 页 20 条，第 2 页 1 条；总数仍按后端字符串返回 |
| 周期调度 | 真实 | 启用产生 CRON 成功日志，暂停后 7 秒观察窗口内不新增日志 |
| 筛选、服务切换、失败重试、只读权限、运行中限制 | 隔离 | 使用现有 6 项用例，真实页面、虚构 API 数据 |

### 已完成轮次

| 轮次 | 结果 | 耗时 | 证据目录（相对本目录） |
| --- | --- | --- | --- |
| 既有在线隔离测试 | 6 通过 | 371.60 秒 | `.e2e/job-online-20261116/summary.md` |
| 真实确定性复测、修复前 | 2 通过、2 失败 | 45.02 秒 | `.e2e/job-live-baseline4-20261116/summary.md` |
| 在线真实校验与周期调度 | 2 通过 | 126.57 秒 | `.e2e/job-live-online-20261116/summary.md` |
| 修复后真实确定性回归 | 4 通过 | 35.31 秒 | `.e2e/job-live-fixed-20261116/summary.md` |
| 修复后隔离确定性回归 | 6 通过 | 14.23 秒 | `.e2e/job-fixed-baseline-20261116/summary.md` |
| 修复后在线真实生命周期与分页 | 2 通过 | 261.02 秒 | `.e2e/job-live-fixed-online-20261116/summary.md` |

上述轮次 `retries: 0`；无 flaky、interrupted 或显式 skipped。在线真实测试是分轮执行，不能描述为一次全套通过。

真实轮次对应的 `*-evidence/*.json` 保存断言与清理结果。修复前 `validLogTime=false`、`paginationText=""`；修复后 `validLogTime=true`、`paginationText="共 21 条20条/页 1 2"`、`page2=true`，4 条用例均 `cleaned=true`。

修复后的在线 Agent 复测同样确认 `validLogTime=true`、`page2=true`，两条用例均清理完成。真实在线覆盖由前轮校验与周期调度 2 项通过、修复后生命周期与分页 2 项通过组成。没有未解决的本轮产品缺陷。

后端 `JobStoreTests`、`JobServiceTests`、`JobEnablementTests`：10 项通过，0 失败、0 错误、0 跳过，日志 `/tmp/b-scheduler-job-tests.log`。改动文件 ESLint、Prettier、测试入口 TypeScript 检查和 Git diff 空白检查通过；未执行前端生产构建或全项目类型检查。

## 复跑命令

从 `pigx-ui-vue/tests/agent-e2e` 执行。真实账号通过现有安全环境配置提供，不在报告记录明文；需设置 `E2E_LIVE_USERNAME` 和 `E2E_LIVE_PASSWORD`。

```sh
pnpm test --config job.config.ts --output .e2e/job-baseline-new
E2E_EVIDENCE_DIR=.e2e/job-live-new-evidence pnpm test --config job-live.config.ts --output .e2e/job-live-new
E2E_MODEL_ID=gpt-6.1-sol E2E_EVIDENCE_DIR=.e2e/job-live-ai-new-evidence pnpm test:ai --config job-live.config.ts --no-cache --output .e2e/job-live-ai-new
```

## 后续：移除任务元信息表（21:08 验证）

按用户要求，后端移除 `pigx_job` DDL、`JobEntity` 和 `JobMapper`。任务数据存入 db-scheduler 的 `task_data`，只另保留 `pigx_job_log` 执行日志。暂停保留调度实例；任务查询使用引擎原生接口，服务、租户筛选和任务分页在内存完成，日志仍使用原有 Mapper 分页。

- 后端 `JobLogStoreTests,JobServiceTests,JobEnablementTests` 共 10 项通过，0 失败、0 错误、0 跳过。测试只建调度表与日志表，明确断言 `pigx_job` 不存在；验证任务数据保存、编辑、多实例互斥、运行中暂停、日志历史、隔离和调度行锁回滚。日志：`/tmp/b-scheduler-two-tables-tests.log`。
- 使用本工作区 `./startup.sh --backend` 重建并启动，进程 PID 20455，工作目录为本工作区 `pigx/pigx-boot/target`，端口 9999，启动日志确认应用就绪。构建后的 common-job JAR 不再包含旧元信息实体、Mapper 和 Store。
- 本轮真实联调为确定性驱动，未运行在线 Agent：生命周期、非法 Cron/租户头、21 条分页、周期启停 **4 项全部通过**，35.57 秒，0 重试、0 跳过、0 中断。
- 报告：`.e2e/job-two-tables-live-20261116/summary.md`；4 份 `.e2e/job-two-tables-live-20261116-evidence/*.json` 均确认 `cleaned=true`。
- 各数据库建表脚本现均只含两张表。未对已有数据库执行 DROP TABLE，未自动迁移旧的任务元信息。
