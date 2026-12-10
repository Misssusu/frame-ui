# AIFlow 模板变量 Agent E2E 验收（VUE）

日期：2026-10-29。目标：本轮模板变量自动补齐改动，代表节点为 LLM 与图片生成。

## 环境与边界

- 分支：`ai-dev-next`，保留已有未提交改动。
- 前端：`http://127.0.0.1:8888`；真实管理端页面与独立 Chromium 上下文。
- 框架：`e2e 0.19.0`、`@e2e-dev/web 0.14.0`，Node `22.22.3`；未升级依赖。
- 模型：`chatgpt.responses/gpt-6.1-sol`，沿用测试包已有授权。
- 在线命令使用 `--no-cache --trace on`，在线首轮有 15 个 Agent 操作步骤、38 次模型调用。报告中的 cached tokens 是模型供应方输入缓存，不是动作回放。
- 默认隔离：业务请求由现有 fixture 限定在 `/api/` 前缀并拦截，未知请求失败；保存请求的 DSL、变量来源、调用次数和不发布条件由确定性断言检查。没有写入真实后端或创建真实业务数据，不需要业务清理。
- React 复用服务；Vue 按 `startup --frontend` 启动。未启动或重启后端，未执行生产构建。

## 覆盖与在线结果

| 场景                                                           | 在线结果                     |
| -------------------------------------------------------------- | ---------------------------- |
| 模板输入：消息自动补齐、属性去重、来源绑定、移除引用后保存重开 | 首轮 failed；定向复测 passed |
| 模板输入：复杂表达式不推断，图片固定输入保持且补齐新变量       | 首轮 passed                  |

第一条检查：无需点新增，表达式生成 arg1/profile；重复引用与对象属性按根变量去重；来源由用户选择；被引用变量不能删除；移除引用保留绑定并提示；保存请求保留来源；重新加载详情不重复生成；手动清理未引用变量可保存。

第二条检查：复杂表达式 `${manual!"fallback"}` 不自动推断；图片的 prompt/image 固定输入保留；`${subject}` 重复出现只新增一行；选择来源后保存重开保持三个输入。

## 各轮记录

表中只统计选中项；其他文件因筛选未执行，不计作本次通过。

| 轮次与原始报告                                                                                          | 通过 / 选中 | 失败 | flaky / interrupted / skipped | 耗时    | 退出码 |
| ------------------------------------------------------------------------------------------------------- | ----------- | ---- | ----------------------------- | ------- | ------ |
| [template-inputs-baseline-20261029](.e2e/template-inputs-baseline-20261029/report.json)                 | 0 / 2       | 2    | 0 / 0 / 0                     | 27.41s  | 1      |
| [template-inputs-baseline-retest-20261029](.e2e/template-inputs-baseline-retest-20261029/report.json)   | 1 / 2       | 1    | 0 / 0 / 0                     | 7.57s   | 1      |
| [template-inputs-baseline-retest2-20261029](.e2e/template-inputs-baseline-retest2-20261029/report.json) | 0 / 1       | 1    | 0 / 0 / 0                     | 33.01s  | 1      |
| [template-inputs-baseline-retest3-20261029](.e2e/template-inputs-baseline-retest3-20261029/report.json) | 0 / 1       | 1    | 0 / 0 / 0                     | 2.61s   | 1      |
| [template-inputs-baseline-retest4-20261029](.e2e/template-inputs-baseline-retest4-20261029/report.json) | 2 / 2       | 0    | 0 / 0 / 0                     | 11.36s  | 0      |
| [template-inputs-online-20261029](.e2e/template-inputs-online-20261029/report.json)                     | 1 / 2       | 1    | 0 / 0 / 0                     | 781.82s | 1      |
| [template-inputs-online-retest-20261029](.e2e/template-inputs-online-retest-20261029/report.json)       | 1 / 1       | 0    | 0 / 0 / 0                     | 179.59s | 0      |

## 归因与调整

- 确定性首轮两条失败：测试在输入后按 Escape，关闭了节点面板，导致随后编辑器断言找不到元素。修正测试步骤。
- 同时捕获产品异常：输入 `$` 后立即关闭节点面板，待执行的补全回调访问已销毁的 CodeMirror，报 `Cannot read properties of null (reading showHint)`。`CodeEditor.vue` 用 `editor?.showHint(...)` 作单行保护。最终图片用例末尾保留驱动执行的快速关闭回归，并检查无浏览器异常。
- 第一次复测图片场景通过，消息场景存在两个同名 option；第二次复测可见浮层定位仍受到关闭动画影响；第三次复测暴露 DOM 查询不接受 Playwright 的 `:visible` 伪类。均为新增测试定位缺陷。
- 最终按当前 combobox 的 `aria-controls` 精确定位列表，确定性第四次复测两条通过。首轮和每次复测的报告均保留。
- 在线首轮消息场景运行约 480 秒后在最后保存时报 `STEP_TIMEOUT: agent.act exceeded its 240000 ms timeout`：此前所有操作已通过，隔离接口也收到两次正确保存，但 Agent 操作未按时返回，故仍记为失败。保持源码和断言不变，关闭动作缓存，使用独立目录定向复测；见上表，不能写成首轮全部通过。
- Agent 执行打开节点、编辑模板、选择来源、删除变量、保存和重开后的打开节点；登录隔离、页面刷新、接口断言、快速关闭负向步骤由驱动负责。

## 证据与未覆盖项

- [功能用例](specs/ai-flow-template-inputs.e2e.ts)
- [在线摘要](.e2e/template-inputs-online-20261029/summary.md)
- [在线原始报告](.e2e/template-inputs-online-20261029/report.json)
- [在线定向复测报告](.e2e/template-inputs-online-retest-20261029/report.json)
- Trace 和截图在 `.e2e/template-inputs-online-20261029/results/<test>/`，请求/DSL 证据由用例及报告保留。
- 在线首轮 token 总量：213559，供应方缓存 token：64512。
- 定向复测 token 总量：155529，供应方缓存 token：43776。
- 未覆盖真实后端持久化、模型实际生成、发布执行、其他浏览器，以及所有模板节点逐个验收；不能将这两条场景通过扩展为完整业务链通过。
- 本轮相关文件 ESLint 和 `git diff --check` 通过；格式检查按修改文件执行。

## 复跑

从 `pigx-ui-vue` 根目录运行（需已有前端服务与模型授权）：

```bash
pnpm --dir tests/agent-e2e test specs/ai-flow-template-inputs.e2e.ts --output .e2e/template-inputs-baseline-new
E2E_EVIDENCE_DIR=.e2e/template-inputs-online-new/evidence pnpm --dir tests/agent-e2e test:ai specs/ai-flow-template-inputs.e2e.ts --no-cache --trace on --output .e2e/template-inputs-online-new
```
