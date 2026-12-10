# PIGX 本地工作流修改 E2E 报告

日期：2026-10-17（Asia/Shanghai）。分支：`ai-dev-next`，测试工作区已有未提交修改。

## 环境与边界

- Vue：`http://127.0.0.1:8888`，通过 `startup --frontend` 启动并验证 HTTP 200；首次启动后连接中断，保持启动命令会话后恢复。
- Chromium 1440×1000；Node 22.22.3；`e2e 0.19.0` / `@e2e-dev/web 0.14.0`，沿用现有依赖。
- 在线模型：`chatgpt.responses/gpt-6.1-sol`；`--no-cache` 禁用动作回放，供应商 token 缓存不等于动作回放。3 个独立浏览器 worker，重试 0。
- 使用真实 Vue 页面，独立虚构登录态，源站 `/api/**` 由 fixture 拦截，未知接口失败。所有草稿、消息已读和催办副作用仅发生在内存 fixture，无真实业务数据写入，无需后台清理。
- 后端未启动或重启，未执行生产构建。React 未运行页面 E2E：本地无运行服务，workspace 固定 `startup --frontend` 启动 Vue；仅执行相关现有浏览器组件测试。

## 覆盖表

| 场景 | 界面与请求断言 | 边界 |
| --- | --- | --- |
| 无草稿、新建保存、继续填写 | 恢复金额 321，保存 flowId 与 payload 正确 | 隔离 |
| 删除取消、确认删除 | 取消无 DELETE；确认仅目标 id + revision；另一流程原稿保留 | 隔离 |
| 新建保留旧稿、流程隔离 | 空白新表单、两流程分别恢复 111/222，无额外写入 | 隔离 |
| 设计恢复修改及两类草稿 | revision 递增、流程名及提醒配置保留、申请重新打开恢复 | 隔离 |
| 催办成功、限频错误 | 两次请求，第二次显示注入的限频错误 | 隔离，不证明后端计时 |
| 统一铃铛 | 待办/催办/超时消息对应正确审批，普通消息正文、已读、轮询、标签唯一 | 隔离 |
| 失效任务 | 提示已结束或转交，不打开空审批、不提交 | 隔离；部分由确定性驱动执行 |
| 超时提醒配置 | 120 保存与重载；负数、小数、超过最大值归一化；0 关闭 | 隔离；边界输入由驱动执行 |
| 超时消息 | taskId 正确、一次已读请求、未执行审批 | 隔离 |
| 流程版本 | 旧版只读/隐藏、新版可编辑、嵌套字段保留；缺快照错误 | 隔离 |
| 新增回调地址用例 | FTP 地址显示错误；HTTPS 修正后错误消失，草稿 payload 与重载回显一致 | 隔离，不投递真实回调 |

## 首轮问题与测试调整

1. 初始 12 条均为 APP_UNREACHABLE，退出码 3；未进入业务操作，不计作产品缺陷。
2. 服务恢复后 8 条通过、4 条失败：删除按钮国际化文本含空格，旧 `.draft-row` 样式类已移除，申请草稿旧提示及“申请草稿箱”入口已改变，“回调记录”入口已移除。
3. 按当前界面更新定位：按“继续填写”按钮计数、确认框使用“取 消/确 认”，申请通过流程卡片恢复；以请求和持久 fixture 状态替代短暂成功 toast。
4. `FlowWorkspaceController` 当前 diff 移除了查询回调和重试端点，当前页面也无入口。旧“催办限频与失败回调重试”用例缩为催办与限频提示，显式断言无回调记录按钮；这不是手动重试功能通过。
5. 新增 `specs/flow-callback.e2e.ts`，覆盖非法地址修正和保存回显。不修改产品代码。

## 补充验证

- Vue 现有 `FlowApplicationDraftDialog.spec.cjs`、`designDraft.spec.cjs`、`startFlow.spec.cjs`：6 条通过。
- React 现有 `tests/layout/message-bell.test.tsx` 与 `tests/views/flow/workspace.test.tsx`：2 文件、3 条通过（Vitest Chromium 浏览器组件测试，不算完整页面 E2E）。
- 本次三个 E2E 文件 ESLint、Prettier 检查通过；Vue、React `git diff --check` 通过。

## 未覆盖

后端数据库持久化、租户权限、SQL 迁移、定时提醒的实际时间及投递、回调 HTTP 执行及重试；React 完整页面 E2E；Vue/React 草稿格式互拒；非法回调地址的完整发布拦截；真实流程提交/审批；多浏览器、窄屏及深色视觉验收。当前通过结果不能扩大为完整后端业务链通过。

## 复跑命令

在 `/Users/lengleng/work/dev1227/pigx-ui-vue` 执行，前端就绪后运行；使用新输出目录保留既有证据：

```sh
E2E_EVIDENCE_DIR=.e2e/flow-new-baseline/evidence pnpm --dir tests/agent-e2e test 'specs/flow-*.e2e.ts' --output .e2e/flow-new-baseline --workers 3
E2E_EVIDENCE_DIR=.e2e/flow-new-online/evidence pnpm --dir tests/agent-e2e test:ai 'specs/flow-*.e2e.ts' --no-cache --output .e2e/flow-new-online --workers 3
```

## 各轮结果

在线首轮 **12 条通过，1 条失败；该失败用例单独复测通过**。确定性首轮（服务恢复后）8 条通过、4 条失败；修正旧测试后定向执行 6 条全部通过（含 4 条原失败、1 条同文件原通过及 1 条新增）。

| 轮次 | 通过 | 失败 | 跳过/中断 | runner flaky | 耗时 | 退出码 | 报告 |
| --- | ---: | ---: | --- | ---: | --- | ---: | --- |
| 环境首轮 | 0 | 12 | 0/0 | 0 | 2.52s | 3 | [报告](.e2e/flow-20261017-baseline/summary.md) |
| 确定性首轮 | 8 | 4 | 0/0 | 0 | 77.72s | 1 | [报告](.e2e/flow-20261017-baseline2/summary.md) |
| 确定性定向复测及新增 | 6 | 0 | 0/0 | 0 | 14.49s | 0 | [报告](.e2e/flow-20261017-retest/summary.md) |
| 在线 Agent 首轮 | 12 | 1 | 0/0 | 0 | 214.99s | 1 | [报告](.e2e/flow-20261017-online/summary.md) |
| 在线 Agent 定向复测 | 1 | 0 | 0/0 | 0 | 83.51s | 0 | [报告](.e2e/flow-20261017-online-retest/summary.md) |

各轮均无 runner 自动重试。跨轮存在 1 条不稳定用例，虽然 runner 的单轮 flaky 字段为 0，不能据此称零波动。未被选中的其他功能不计入本次执行/跳过统计。

### 在线逐项结果

| 用例 | 首轮 | 复测 |
| --- | --- | --- |
| 统一铃铛：三类流程消息跳审批、普通消息读正文、已读与更多入口 | failed | passed |
| 统一铃铛：已结束或转交任务提示错误，不打开空审批 | passed | 无需复测 |
| 任务完成通知：非法协议提示，修正后草稿保存与回显 | passed | 无需复测 |
| 申请草稿：无草稿直接新建，保存后继续填写恢复原值 | passed | 无需复测 |
| 申请草稿：取消删除保留原稿，确认删除仅删除目标草稿 | passed | 无需复测 |
| 申请草稿：新建保留旧稿，不同流程的列表与恢复内容隔离 | passed | 无需复测 |
| 超时配置：开启、边界、草稿回显与关闭 | passed | 无需复测 |
| 超时消息：打开对应审批并标记已读 | passed | 无需复测 |
| 超时消息：任务失效提示 | passed | 无需复测 |
| 版本切换：旧版只读与隐藏、新版可编辑、原有嵌套字段保留 | passed | 无需复测 |
| 缺少快照：提示错误且不打开任务详情、不发送审批 | passed | 无需复测 |
| 两类草稿：设计恢复修改保存、申请填写保存后重新打开恢复 | passed | 无需复测 |
| 催办成功与限频错误提示 | passed | 无需复测 |

### 铃铛点击异常：保留为待确认风险

- [首轮 trace](.e2e/flow-20261017-online/results/flow-bell-fbf40b0c9317b836/trace.md) 的 step 34 记录 `tap(target=n12017)`，节点名称为“超时提醒铃铛验收”，之后出现“删除消息”确认框。Agent 取消并报告失败。
- [请求证据](.e2e/flow-20261017-online/evidence/bell-main-requests.json) 中 `unexpected=[]`，没有删除请求；首轮未完成该用例后续断言。
- 未修改产品、测试提示或定位，原用例单独在线复测通过。页面中消息标题与删除按钮共处同一内容容器；现有证据不能确认是稳定产品缺陷，还是框架文字节点点击落点/时序问题。
- 结论：本轮没有确认稳定可复现的产品缺陷，但统一铃铛存在一次自动化点击异常，稳定性仍需关注。未将失败隐藏、跳过或改成通过。
- 在线首轮 90 次模型调用，约 512.3k tokens；复测 18 次，约 127.2k tokens。动作缓存关闭，输出的 cached 百分比为供应商输入 token 缓存。

## 本轮文件改动

仅调整 `specs/flow-drafts.e2e.ts`、`specs/flow-workspace.e2e.ts`，新增 `specs/flow-callback.e2e.ts` 与本报告。保留用户原有 `support/flow-workspace.ts` 和产品改动；未提交 Git。

运行证据和各轮原始 `report.json`、请求 JSON 均位于相应 `.e2e/flow-20261017-*` 目录。前端开发服务保持运行。
