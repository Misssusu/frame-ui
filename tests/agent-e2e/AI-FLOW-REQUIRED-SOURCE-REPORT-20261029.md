# aiFlow 使用中变量来源校验 — Vue

日期：2026-10-29（Asia/Shanghai），分支 ai-dev-next。保留原有未提交修改。

## 实现与验收结论

- 允许保存不完整草稿；模板使用的变量必须绑定有效来源，检查时报错、调试/试运行及发布阻断。
- 空来源显示“变量 arg1 必须选择有效来源”；失效节点、输出字段、上游连线、环境变量或越界循环变量显示来源不可用。
- 输入行即时显示错误，补齐来源后消失。未引用的保留变量不因空来源阻断；节点自身必需输入和多模态输入继续校验。
- 模板校验复用来源选择器使用的上游图和输出字段展开规则；工作流入口传递环境变量，循环体传递循环作用域。保留所有保存/发布协议。
- 新增 1 条完整交互主路径、1 条确定性来源有效性用例，后者包括 8 个无效来源/作用域断言和 4 个有效/未使用保留断言。
- 最终确定性相关回归 4 条通过；在线首轮 1 条失败，调整测试操作后定向复测 1 条通过，不能记为在线首轮全部通过。

## 环境和隔离边界

复用 http://127.0.0.1:8888 开发服务，e2e 0.19.0 / @e2e-dev/web 0.14.0 / Node 22.22.3 / Chromium。未升级依赖、未启停后端。

在线模型 chatgpt.responses/gpt-6.1-sol；--no-cache 关闭动作回放，供应方 cached tokens 是输入缓存。独立浏览器会话，虚构数据，限定 /api/ 业务请求拦截，未知接口失败。测试保存和发布只写 fixture，没有真实业务数据副作用，无须清理真实后台。

## 覆盖表

| 场景 | 界面与请求预期 | 验证方式 |
| --- | --- | --- |
| 模板引用 arg1，来源空 | 字段/检查错误可见；草稿请求保留空来源且不含 enabled | 页面与请求断言；Agent 操作保存 |
| 未绑定时发布 | 显示检查错误，保存请求次数不增加 | Agent 点击发布，驱动断言 |
| 未绑定时调试 | 试运行按钮禁用；无执行请求 | 确定性按钮/未知接口断言 |
| 选择有效上游 | 字段错误消失，unused 仍为空；发布 enabled=1 | Agent 选择来源及发布，驱动断言 |
| 绑定后的调试 | 试运行恢复可用 | 确定性验证 |
| 来源失效与作用域 | 空/格式损坏/已删节点/已删字段/非上游/已删环境变量/循环泄漏/移除连线均无效；上游/环境/循环体/未使用保留有效 | 浏览器加载实际 validateNode 模块，确定性断言 |
| 原有模板补齐与去重 | 绑定保留、保存重开、图片固定输入等既有断言通过 | 确定性回归 |

Agent 只执行 act 包裹的动作；登录隔离、初始化、部分开关面板、填写调试入参、展开正向发布菜单及精确断言由驱动执行。来源有效性矩阵不计为 Agent 推理。

## 各轮记录

仅统计选中项，过滤排除的其他文件不计入 skipped/通过。自动 retries=0，所有复测使用独立目录。

| 原始报告 | 通过/选中 | 失败 | flaky/interrupted/skipped | 耗时 | 退出码 |
| --- | --- | --- | --- | --- | --- | --- |
| [required-source-before-20261029](.e2e/required-source-before-20261029/report.json) | 0/1 | 1 | 0/0/0 | 12.75s | 1 |
| [required-source-baseline-20261029](.e2e/required-source-baseline-20261029/report.json) | 0/1 | 1 | 0/0/0 | 4.32s | 1 |
| [required-source-baseline-retest-20261029](.e2e/required-source-baseline-retest-20261029/report.json) | 0/1 | 1 | 0/0/0 | 12.51s | 1 |
| [required-source-baseline-retest2-20261029](.e2e/required-source-baseline-retest2-20261029/report.json) | 0/1 | 1 | 0/0/0 | 12.61s | 1 |
| [required-source-baseline-retest3-20261029](.e2e/required-source-baseline-retest3-20261029/report.json) | 0/1 | 1 | 0/0/0 | 2.05s | 1 |
| [required-source-baseline-retest4-20261029](.e2e/required-source-baseline-retest4-20261029/report.json) | 1/1 | 0 | 0/0/0 | 6.12s | 0 |
| [required-source-final-baseline-20261029](.e2e/required-source-final-baseline-20261029/report.json) | 4/4 | 0 | 0/0/0 | 18.19s | 0 |
| [required-source-online-20261029](.e2e/required-source-online-20261029/report.json) | 0/1 | 1 | 0/0/0 | 97.27s | 1 |
| [required-source-agent-setup-baseline-20261029](.e2e/required-source-agent-setup-baseline-20261029/report.json) | 1/1 | 0 | 0/0/0 | 6.21s | 0 |
| [required-source-online-retest-20261029](.e2e/required-source-online-retest-20261029/report.json) | 1/1 | 0 | 0/0/0 | 62.63s | 0 |

## 失败归因

修改后确定性首轮因 getByText 同时匹配多个提示失败；随后 alert 的 accessible name 不存在、通用 alert 选择器包含说明性提示，分别导致定位失败。第二次复测因修改脚本路径错误未应用定位调整，仍执行旧断言；首轮及全部复测报告均保留。最终定位到变量列表中的字段提示后通过。

在线首轮：Agent 绑定成功后误点关闭，随后返回/导航重新加载旧草稿，未保存绑定丢失，发布再次被正确阻断。trace 显示这组导航操作。调整为驱动展开保存菜单、Agent 点击已显示的保存并发布，未修改业务代码或弱化请求断言；在线定向复测通过。

## 静态检查与原有基线

本次修改文件 ESLint、Prettier、git diff --check 通过。Vue 未执行全项目类型检查或生产构建。

本次未覆盖真实后端持久化、外部模型执行、多浏览器、完整复杂 FreeMarker 指令语义和深色/窄屏视觉验收。恢复后验证试运行按钮可用，未进一步执行 Vue 试运行请求。

## 证据与复跑

- [用例](specs/ai-flow-required-source.e2e.ts)
- [最终在线报告](.e2e/required-source-online-retest-20261029/report.json)
- [在线复测摘要](.e2e/required-source-online-retest-20261029/summary.md)
- 各轮 results/ 目录保留 trace.md 和截图；日志及基线对照在 .e2e/required-source-verification-20261029/。

从 pigx-ui-vue 根目录执行：

```sh
pnpm --dir tests/agent-e2e test specs/ai-flow-required-source.e2e.ts specs/ai-flow-template-inputs.e2e.ts --trace on --output .e2e/required-source-next-baseline
pnpm --dir tests/agent-e2e test:ai specs/ai-flow-required-source.e2e.ts --grep '使用中的变量' --no-cache --trace on --output .e2e/required-source-next-online
```
