# 变量聚合节点 Agent E2E 测试报告

日期：2026-10-30，Asia/Shanghai。在线运行时间 19:31:33–19:34:46。

## 结果与边界

确定性首轮 0/2 通过，修正测试数据后复测 2/2 通过；在线 Agent 首轮 2/2 通过。已覆盖范围未发现产品缺陷。只新增测试与报告，未修改产品代码，保留原有功能修改和已暂存的原型删除。

目标为 `pigx-ui-vue`，分支 `ai-dev-next`，基于当前未提交代码。页面为 `http://127.0.0.1:8888/#/aiFlow/process/fixture-aggregate`。复用现有 Vite 服务，不启停后端、不执行生产构建。

测试使用真实 Vue 页面、独立浏览器会话、虚构 DSL 与登录态。复用 `support/knowledge-i18n.ts` 的限定源站 `/api/` 拦截，在其中增加 aiFlow 详情和保存处理；未声明接口返回 501 并触发断言失败。保存只修改测试进程内存，不写真实后端，无真实测试数据需要清理。

框架：`e2e@0.21.3`、`@e2e-dev/web@0.15.3`；Node v22.22.3，Chromium，1440×1000。在线模型沿用 `chatgpt.responses/gpt-6.1-sol`，reasoningEffort=max、serviceTier=priority。共 32 次模型调用，190.6k tokens。使用 `--no-cache` 禁用动作回放；供应商输入 token 缓存约 26%，不代表动作回放。

## 覆盖表

| 场景 | 界面断言 | 请求或副作用断言 | 结果 |
| --- | --- | --- | --- |
| 唯一上游 Switch 自动识别 | 打开面板后来源显示 branch | 保存 sourceNodeId=branch | 基线复测、在线首轮通过 |
| 同字段双分支来源 | 分支1选 alpha.result，分支2选 beta.result | sources 精确包含 branchIndex 0、1 两项 | 同上 |
| 自动命名与去重 | field1→result，field2→result2 | 保存两项字段名正确 | 同上 |
| 部分分支留空 | 第二个字段仅分支1有来源，无字段错误 | 第二项 sources 仅包含分支0 | 同上；未验证后端 null 值 |
| 下游展开与引用 | 结束节点可选 result.result | inputParams 精确保存 aggregate.result.result | 同上 |
| 旧格式迁移 | answer 及原来源回显正常 | 保存仅有 name、sources，不含旧 branchIndex/source | 同上 |
| 新字段无任何来源 | 显示字段级错误，试运行禁用 | 发布被阻断，保存次数仍为1 | 同上 |
| 删除无效字段恢复 | 保留 answer、无字段错误、试运行恢复可用 | 不产生额外保存 | 同上 |

Agent 执行新增字段、选择各分支来源、选择下游变量、保存、尝试发布及删除字段。DSL 装载、打开/关闭节点面板和关闭校验面板由确定性驱动执行；没有测试从节点库拖拽搭建拓扑。所有通过由 UI 或请求数据断言决定。

## 各轮证据

| 轮次 | 通过 | 失败 | 范围内未执行 | flaky / interrupted | 退出码 | 耗时 | 报告 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 确定性首轮 | 0 | 2 | 0 | 0 / 0 | 1 | 21.65s | [.e2e/aggregate-baseline/summary.md](.e2e/aggregate-baseline/summary.md) |
| 确定性修正复测 | 2 | 0 | 0 | 0 / 0 | 0 | 11.11s | [.e2e/aggregate-baseline-r2/summary.md](.e2e/aggregate-baseline-r2/summary.md) |
| 在线 Agent 首轮 | 2 | 0 | 0 | 0 / 0 | 0 | 192.67s | [.e2e/aggregate-online/summary.md](.e2e/aggregate-online/summary.md) |

每个目录保留 `report.json`、`results/<test>/trace.md` 和截图。所选用例每条均只有一次 attempt；其他功能的 filtered 项不计入本次范围。

首轮归因：测试给结束节点配置空模板，EndPanel 按既有逻辑自动补入 `${result}` 和对应输入，导致精确输入列表断言失败；测试开始节点没有必需输入，且结束模板为空，导致删除无效聚合字段后全流程仍不能试运行。修正 fixture 为合法开始输入和固定结束文本，两项复测通过，未改产品实现。

请求证据：[主路径](.e2e/aggregate-online-evidence/main.json)、[旧格式与失败路径](.e2e/aggregate-online-evidence/legacy.json)。已人工查看基线的双字段配置截图，字段名与分支来源显示正常；未做视觉像素基线比较。

## 未覆盖

- 真实后端执行、持久化、发布成功、多个激活分支的端口优先级、无来源返回 null、下游只执行一次。
- Question 分类、多个可选/已占用来源的自动识别边界、拓扑非法组合。
- 来源类型冲突、嵌套聚合防环、字段手动改名、刷新后恢复、深色模式和其他浏览器。
- 交接文档所述后端 21 条用例属于历史记录，本次未运行，未计为本次通过。

## 复跑

从 `pigx-ui-vue` 执行。复跑应使用新输出目录，避免覆盖本轮证据：

```sh
E2E_EVIDENCE_DIR=.e2e/aggregate-next-baseline-evidence pnpm --dir tests/agent-e2e test specs/ai-flow-variable-aggregator.e2e.ts --output .e2e/aggregate-next-baseline --trace on
E2E_EVIDENCE_DIR=.e2e/aggregate-next-online-evidence pnpm --dir tests/agent-e2e test:ai specs/ai-flow-variable-aggregator.e2e.ts --no-cache --output .e2e/aggregate-next-online --trace on
```

验证：新增 spec 的 ESLint、Prettier 检查通过；仓库 `git diff --check` 通过。未运行生产构建或全仓类型检查。
