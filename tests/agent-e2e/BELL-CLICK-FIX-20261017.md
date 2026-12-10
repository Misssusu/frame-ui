# 铃铛消息误触删除：定位与修复

日期：2026-10-17；Vue 管理端，分支 `ai-dev-next`，保留原有未提交改动。

## 原因与证据

消息标题原本是 `.purple_border` 容器的直接文本，该容器还包含内联删除按钮。`@e2e-dev/web 0.14.0` 的语义读取将容器直接文本展示为标题节点，而 tap 会对关联元素执行 Playwright click（默认中心落点）。Agent 选中标题节点后，容器中心可能落在内部删除按钮上；按钮的 `@click.stop` 此时执行的是删除逻辑，并非消息打开逻辑。

- 前一轮在线 [失败 trace](.e2e/flow-20261017-online/results/flow-bell-fbf40b0c9317b836/trace.md) step 34：选择“超时提醒铃铛验收”节点后打开删除确认，取消后未发送 DELETE。
- 本轮先尝试精确标题定位，[结果](.e2e/bell-fix-before/summary.md) 是找不到独立标题元素：容器完整文本还含“删除”。这次是定位诊断失败，不是点击复现。
- 随后对 `.purple_border` 中心执行确定性点击，稳定出现删除确认，原回归断言“确认框数量为 0”实际为 1：[复现 trace](.e2e/bell-fix-repro/results/flow-bell-f85aab6c15838d70/trace.md)。证明问题不依赖模型随机选择删除按钮。

## 最小修复

仅修改 `src/layout/navBars/breadcrumb/userNews.vue` 的消息内容布局：

- 标题放进独立 `span`，语义节点与实际文字区域对应。
- 内容行使用 flex；标题可收缩并换行，删除按钮不收缩，二者区域分离。
- 保留外层消息点击、删除确认、阻止冒泡、国际化与原有主题颜色；不修改接口和业务逻辑。

新增 1 条回归用例，检查原容器中心落点、精确标题点击、无删除确认和无 DELETE，以及浅色/深色下标题与删除按钮区域不重叠。复用原有删除用例，增加铃铛中取消后再确认的步骤；取消确认会让外层铃铛收起，因此测试显式重新打开铃铛，不修改产品行为。

## 验证边界

真实 Vue 页面与 Chromium，`http://127.0.0.1:8888`；`e2e 0.19.0`、`@e2e-dev/web 0.14.0`。API 全部隔离、虚构消息和登录态，无真实数据删除或审批。在线使用 `chatgpt.responses/gpt-6.1-sol`，关闭动作缓存，重试 0。

复测覆盖流程消息跳审批、普通消息正文、已读与轮询、失效任务、原中心落点、标题打开、铃铛删除取消/确认，以及全部列表删除失败/重试/末页回退。确定性驱动负责原落点、布局断言和失效任务；其余 `act` 操作在在线模式由 Agent 执行。

未验证真实后端、多浏览器或完整窄屏视觉表现。浅色/深色验证限于本次标题与删除按钮布局分离；没有新增颜色覆盖。

## 执行结果

在线首轮 **4 条通过、1 条测试时序断言失败；调整断言位置后，1 条定向复测通过**。原“点击标题触发删除确认”问题在确定性回归及在线 Agent 中均已通过。

| 轮次 | 通过 | 失败 | 跳过/中断/flaky | 耗时 | 退出码 | 报告 |
| --- | ---: | ---: | --- | --- | ---: | --- |
| 精确定位诊断 | 0 | 1 | 0/0/0 | 33.00s | 1 | [结果](.e2e/bell-fix-before/summary.md) |
| 修复前中心点击复现 | 0 | 1 | 0/0/0 | 13.08s | 1 | [结果](.e2e/bell-fix-repro/summary.md) |
| 修复后确定性首轮 | 4 | 1 | 0/0/0 | 38.91s | 1 | [结果](.e2e/bell-fix-baseline/summary.md) |
| 确定性定向复测 | 2 | 0 | 0/0/0 | 5.62s | 0 | [结果](.e2e/bell-fix-baseline2/summary.md) |
| 在线 Agent 首轮 | 4 | 1 | 0/0/0 | 141.23s | 1 | [结果](.e2e/bell-fix-online/summary.md) |
| 删除断言调整后确定性验证 | 1 | 0 | 0/0/0 | 5.23s | 0 | [结果](.e2e/bell-fix-delete-baseline/summary.md) |
| 在线 Agent 定向复测 | 1 | 0 | 0/0/0 | 38.57s | 0 | [结果](.e2e/bell-fix-online-retest/summary.md) |

确定性首轮的快捷删除失败是新增取消步骤后没有重新打开铃铛；补齐后通过。在线首轮仍在重新打开之前断言消息可见，Agent 返回时浮层已收起，因此出现 `states: hidden (match count 1)`。最终将可见性断言放在重新打开之后，保留“取消无 DELETE、没有读消息、确认仅目标 DELETE、未读标记清除”的断言；确定性和在线复测均通过。

各轮无自动重试、无跳过或中断。成功复测未覆盖或删除失败证据。所有请求证据保存在各轮 `evidence/`，在线 trace 已开启；供应商 token 缓存不等于动作回放。

最终 ESLint、Prettier 检查和 `git diff --check` 通过。未执行生产构建、未提交 Git，用户原有改动保留。

## 复跑

在 `/Users/lengleng/work/dev1227/pigx-ui-vue`，前端就绪后执行；输出目录使用新名称：

```sh
E2E_EVIDENCE_DIR=.e2e/bell-new-baseline/evidence pnpm --dir tests/agent-e2e test specs/flow-bell.e2e.ts specs/message-delete.e2e.ts --output .e2e/bell-new-baseline --workers 2 --trace on
E2E_EVIDENCE_DIR=.e2e/bell-new-online/evidence pnpm --dir tests/agent-e2e test:ai specs/flow-bell.e2e.ts specs/message-delete.e2e.ts --no-cache --output .e2e/bell-new-online --workers 2 --trace on
```
