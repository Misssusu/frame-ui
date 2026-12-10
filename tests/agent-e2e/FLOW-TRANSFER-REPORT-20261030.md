# 审批流程导入导出 E2E 报告（2026-10-30）

> 最新进展：打印模板真实后端链路已在 Vue、React 验证完成，详见文末“打印模板真实后端链路验收”。原“未验证”记录为历史状态。

> 后续修复：Vue 两处界面问题已做最小修改，复测记录见文末。以下首轮发现与历史证据保留。

依据交接文档测试 pigx-flow 审批流程，不涉及 AI Flow，不测试 Vue/React 文件互导。两端均为 ai-dev-next，保留原有未提交功能改动。本次仅新增两端的 `specs/flow-transfer.e2e.ts` 和报告，没有修改产品代码、提交 Git、重启服务或删除交接中遗留草稿。

## 结论与发现

隔离范围内，两端主链路均通过。在线首轮各 1 条通过、1 条失败；修正测试问题后，各 1 条定向复测通过。不是单轮全部通过，也不代表真实后端发布验收完成。

1. **Vue 可访问性问题（低优先级）**：新增导出按钮仅设置外层 tooltip，没有按钮文字或 aria-label。运行时语义树中该按钮没有名称，按“导出”定位失败；Agent 必须悬停识别。建议给按钮添加 `aria-label="导出流程"`，或包含流程名称。代码：`src/views/flow/group/index.vue` 的导出按钮。
2. **Vue 操作栏换行（低优先级）**：1440×1000 视口，固定 300px 操作列中，删除按钮落在第二行；新增导出后当前行操作无法单行显示。该截图已人工检查。建议调整操作列宽或按钮间距。未验证修改前的截图，不能断言换行首次由本次改动引入。
3. **已知查重边界，未新增归因**：两端仍仅拉取前 1000 条记录查重；代码中已有注释、交接已说明。本次验证查重不带 groupId，但没有构造 1001 条场景验证漏检。

Vue 证据：[语义树和 trace](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-baseline-20261030/results/flow-transfer-1d3b33b493ab07b9/trace.md)、[页面截图](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-baseline-20261030/results/flow-transfer-1d3b33b493ab07b9/attempt-1/screenshots/001-failure.png)。截图中的破损流程图标来自虚构 fixture 的 `old-logo`，不作为产品缺陷。

## 环境及边界

- Vue：`http://127.0.0.1:8888/#/flow/group/index`；React：`http://127.0.0.1:5173/#/flow/group/index`，复用现有服务，HTTP 200。
- Node v22.22.3；e2e 0.19.0；@e2e-dev/web 0.14.0；Chromium 153.0.8010.12。沿用现有依赖和登录授权，没有升级依赖。
- 模型：`chatgpt.responses/gpt-6.1-sol`；在线命令均为 `--no-cache`。报告中的 token cached 为供应方输入缓存，不是动作回放。
- 每条独立浏览器上下文、虚构登录与流程；目标 `/api/` 请求全部由既有 fixture 拦截，未知接口返回 501 并断言失败。React fixture 显式补齐 SSE disabled 响应。没有写入真实业务数据，故无本次真实数据清理事项。
- Agent 执行导出点击、保存草稿、切换流程设计、点击发布、普通创建流程；文件上传、文件读取、无效 JSON/同名提示检查由驱动执行。通过与否由确定性断言决定。

## 覆盖

每端 2 条场景用例，第一条为导出—改名导入—恢复—保存—发布拦截主路径；第二条为无效 JSON—同名重试—普通创建路径。

| 检查项 | 预期界面 / 请求副作用 | Vue | React |
| --- | --- | --- | --- |
| 单流程导出 | 下载“迁移验收.json”，解析真实下载文件；只保留 version/name/remark/printTemplate/formConfig/process | 通过 | 通过 |
| 组织引用和节点关系 | 发起人、审批人、nobody.assignedUser 数组清空；节点 id/refuse.nodeId/assignedType 保留 | 通过 | 通过 |
| 表单和打印模板 | 本端表单配置与打印模板精确一致 | 通过 | 通过 |
| 改名导入 | 只写 DESIGN 草稿，flowId 空，跳转 draftId 对应设计器，名称回显 | 通过 | 通过 |
| 草稿再次保存 | 分组、logo、管理员保持空；打印模板仍在 payload | 通过 | 通过 |
| 发布拦截 | 缺少基础信息时提示错误，process/create 请求为 0 | 通过 | 通过 |
| 非 JSON | 显示“文件不是有效的 JSON”，不写草稿 | 通过 | 通过 |
| 同名重试 | 显示同名拒绝，不写草稿；查重 size=1000，不带 groupId | 通过 | 通过 |
| 普通创建回归 | 仍显示默认第一分组 | 通过 | 通过 |

仅使用虚构流程定义；未穷举所有节点、组织字段与表单组件。未单独覆盖 post 类型、条件组织值、表单组织默认值、文件选择取消、接口故障恢复、权限组合、深色或窄屏。发布拦截本轮停在基础信息校验，**没有单独证明基础信息补齐后的空审批人拦截**。

**未验证真实发布后打印模板持久化与重开回显**：交接指出后端新逻辑尚待重启，本轮采用隔离前端测试，没有重启或发布真实流程。因此模板已通过“下载文件—导入草稿—再次保存”验证，尚不能声称完整发布链路通过。

## 各轮记录

下表通过/失败/未执行只统计本轮所选用例；所有轮次 flaky=0、interrupted=0，未执行=0。定向复测未选中的另一条不重复计入。自动重试为 0，历史报告均保留。

| 端 | 轮次与原始报告 | 通过/失败/未执行 | 总耗时 | 退出码 |
| --- | --- | --- | --- | --- |
| vue | [transfer-baseline-20261030](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-baseline-20261030/report.json) | 1/1/0 | 12.68s | 1 |
| vue | [transfer-baseline2-20261030](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-baseline2-20261030/report.json) | 0/1/0 | 1.88s | 1 |
| vue | [transfer-baseline3-20261030](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-baseline3-20261030/report.json) | 1/0/0 | 2.94s | 0 |
| vue | [transfer-guard-baseline-20261030](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-guard-baseline-20261030/report.json) | 1/0/0 | 4.24s | 0 |
| vue | [transfer-online-20261030](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-online-20261030/report.json) | 1/1/0 | 33.63s | 1 |
| vue | [transfer-online-retest-20261030](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-online-retest-20261030/report.json) | 1/0/0 | 162.52s | 0 |
| react | [transfer-baseline-20261030](/Users/lengleng/work/dev1227/pigx-ui-react/tests/agent-e2e/.e2e/transfer-baseline-20261030/report.json) | 0/2/0 | 15.81s | 1 |
| react | [transfer-baseline2-20261030](/Users/lengleng/work/dev1227/pigx-ui-react/tests/agent-e2e/.e2e/transfer-baseline2-20261030/report.json) | 1/1/0 | 4.87s | 1 |
| react | [transfer-baseline3-20261030](/Users/lengleng/work/dev1227/pigx-ui-react/tests/agent-e2e/.e2e/transfer-baseline3-20261030/report.json) | 1/0/0 | 2.74s | 0 |
| react | [transfer-guard-baseline-20261030](/Users/lengleng/work/dev1227/pigx-ui-react/tests/agent-e2e/.e2e/transfer-guard-baseline-20261030/report.json) | 0/1/0 | 34.05s | 1 |
| react | [transfer-guard-retest-20261030](/Users/lengleng/work/dev1227/pigx-ui-react/tests/agent-e2e/.e2e/transfer-guard-retest-20261030/report.json) | 0/1/0 | 32.91s | 1 |
| react | [transfer-guard-retest2-20261030](/Users/lengleng/work/dev1227/pigx-ui-react/tests/agent-e2e/.e2e/transfer-guard-retest2-20261030/report.json) | 1/0/0 | 9.19s | 0 |
| react | [transfer-online-20261030](/Users/lengleng/work/dev1227/pigx-ui-react/tests/agent-e2e/.e2e/transfer-online-20261030/report.json) | 1/1/0 | 90.11s | 1 |
| react | [transfer-online-retest-20261030](/Users/lengleng/work/dev1227/pigx-ui-react/tests/agent-e2e/.e2e/transfer-online-retest-20261030/report.json) | 1/0/0 | 43.21s | 0 |

首轮及调整归因：

- 两端首次基线导出定位不匹配：React 实际名称为“导出迁移验收”；Vue 为无名称图标按钮。改用实际语义/行内位置后可操作。React 另有既有 office fixture 缺少 SSE 接口，已仅在本功能 fixture 补齐。
- 第二轮导出已经发生，但本地框架 0.19 的下载对象只提供相对 path，没有新版 absolutePath；调整为在当前输出目录解析 attempt 下载路径，不改变产品逻辑。
- React 发布拦截扩展时的 500 来自 fixture 使用了 Vue 风格末端 `{}`，React 画布将其当成无类型节点。第一轮修正脚本未命中无空格文本，因此保留的 guard-retest 仍失败；实际改成该端正常 `null` 结构后通过。不作为本次功能缺陷，畸形 JSON 容错也不在交接要求内。
- Vue 在线首轮：Agent 已点击，但指令要求其确认下载完成，Agent 没有下载状态读取能力而报 blocked。改为只负责点击，由驱动校验下载，复测通过。
- React 在线首轮：发布提示是短暂 toast，Agent 完成返回后提示已消失，后置断言失败；将提示断言与 Agent 操作并行启动，复测通过。

## 证据和复跑

每端 `.e2e/transfer-online-retest-20261030/evidence/` 包含 `export.json`、`renamed.json`、`roundtrip.json`（请求与草稿 payload）；首轮在线 `evidence/negative.json` 保存拒绝路径证据。在线 trace 位于各轮 `results/<test>/trace.md`。每端主路径检查导出详情 GET 为 1 次、草稿写入 2 次、发布请求 0 次。

从相应项目根目录执行（输出目录可换新名称）：

```sh
E2E_EVIDENCE_DIR=.e2e/transfer-baseline-new/evidence pnpm --dir tests/agent-e2e test specs/flow-transfer.e2e.ts --output .e2e/transfer-baseline-new
E2E_EVIDENCE_DIR=.e2e/transfer-online-new/evidence pnpm --dir tests/agent-e2e test:ai specs/flow-transfer.e2e.ts --no-cache --trace on --output .e2e/transfer-online-new
```

两端新增 spec 的 ESLint、Prettier 检查及文件级 TypeScript 检查通过；React 使用 TypeScript 6 的 `--ignoreConfig`，Vue 不带该参数。两端 `git diff --check` 通过。没有运行前端生产构建。工作区原有修改保持不变。

## 后续：Vue 界面最小修复与复测

产品文件仅改 `src/views/flow/group/index.vue` 两处：导出按钮添加动态 `aria-label="导出${row.name}"`；操作列宽从 300 调至 340。没有改业务逻辑、权限、按钮顺序或主题颜色，React 未改动。

原有主路径用例改为按“导出迁移验收”名称定位，并加入 1440/1024 两种宽度、浅色/深色下的布局断言：7 个行操作按钮 top 差小于 2px，全部在单元格边界内。窄屏沿用表格横向滚动。深色验收设置项目实际采用的 `data-theme=dark` 和 `dark` class，仅检查本次按钮布局，不等价于主题切换功能验收。

| 轮次 | 通过 | 失败 | 未执行 | 耗时 | 说明 |
| --- | --- | --- | --- | --- | --- |
| [transfer-ui-fix-baseline](.e2e/transfer-ui-fix-baseline/report.json) | 2 | 0 | 0 | 4.90s | 确定性主路径及拒绝路径通过 |
| [transfer-ui-fix-online](.e2e/transfer-ui-fix-online/report.json) | 1 | 1 | 0 | 358.48s | 关闭动作缓存；导出导入主路径通过，第二条 Agent 超时 |
| [transfer-ui-fix-visual](.e2e/transfer-ui-fix-visual/report.json) | 1 | 0 | 0 | 3.59s | 等待加载遮罩消失后补拍截图 |
| [transfer-ui-fix-visual-final](.e2e/transfer-ui-fix-visual-final/report.json) | 1 | 0 | 0 | 3.95s | 使用项目真实深色属性；窄屏滚到操作列后截图，最终布局通过 |

各轮 flaky=0、interrupted=0，自动重试=0。在线失败不能计为通过：非法 JSON 和同名拒绝断言已完成，Agent 也已点击“创建流程”并进入设计器，但 trace 明确记录 `turn 3 got no response in 120s: sending it again`，最终触发 240 秒用例超时。归类为模型响应超时；该用例后续默认分组断言未执行。确定性轮次的完整拒绝/普通创建路径通过，未因这次外部超时修改产品代码。

首批截图捕获了加载遮罩；视觉最终轮已等待遮罩消失。已查看 [1440 浅色截图](.e2e/transfer-ui-fix-visual-final/results/flow-transfer-1d3b33b493ab07b9/attempt-1/screenshots/001.png) 和 [1024 深色截图](.e2e/transfer-ui-fix-visual-final/results/flow-transfer-1d3b33b493ab07b9/attempt-1/screenshots/004.png)，确认操作按钮同排、滚动后全部可见。

新增/修改测试的文件级 TypeScript、ESLint、Prettier 检查通过；`git diff --check` 通过。产品页面 ESLint 修改前后均为同样 6 条未使用 `res` 报错（268/281/294 行，每行两条规则），没有顺带清理。不执行生产构建。


## 超时用例单独在线复跑（2026-10-30 14:07，Asia/Shanghai）

只选择“流程迁移：非法 JSON 拒绝后可重试，同名跨分组拒绝且不写草稿”，没有修改产品代码或测试实现。模型仍为 `chatgpt.responses/gpt-6.1-sol`，关闭动作缓存，使用独立输出目录保留上一轮超时证据。

- 结果：**1 条通过，0 条失败、跳过、flaky、interrupted，退出码 0**。总耗时 41.52 秒，用例耗时 41.16 秒；Agent 3 次模型调用。
- 非法 JSON 提示、同名拒绝、不写草稿和跨分组查重参数断言通过；Agent 点击“创建流程”后，默认首个分组回显断言及未知接口检查均完成。证据中草稿写入为 0、发布请求为 0。
- 报告显示 81% token cached 为供应方输入缓存；本轮使用 `--no-cache`，属于在线推理，不是动作回放。
- 合并上一轮结果应表述为：**Vue 修复后在线首轮 1 条通过，另 1 条超时；本次该条定向复跑通过**。两条均已有通过证据，但不是单轮全部通过。原超时记录保留。

证据：[原始报告](.e2e/transfer-ui-fix-online-negative-retest/report.json)、[trace](.e2e/transfer-ui-fix-online-negative-retest/results/flow-transfer-json-5d1ac28e8375863c/trace.md)、[请求与草稿记录](.e2e/transfer-ui-fix-online-negative-retest/evidence/negative.json)。

复跑命令（Vue 项目根目录）：

```sh
E2E_EVIDENCE_DIR=.e2e/transfer-ui-fix-online-negative-retest/evidence pnpm --dir tests/agent-e2e test:ai specs/flow-transfer.e2e.ts --grep '非法 JSON' --no-cache --trace on --output .e2e/transfer-ui-fix-online-negative-retest
```

本轮仅更新该报告，`git diff --check` 通过，无真实后端写入或清理事项。


## 打印模板真实后端链路验收（2026-10-30 14:11–14:16，Asia/Shanghai）

**补齐此前“真实发布后持久化未验证”的缺口：Vue、React 均已验证通过。** Vue 在修正测试定位器后跨轮完成发布与只读重开，React 在更正测试登录配置后完整链路通过，随后两端均在新的独立浏览器会话中再次只读回验通过。不能表述为真实首轮全部通过。

### 后端重启

按 `.agents/LOCAL-RUN.md`，使用 IDEA MCP 核对唯一 `PigxBootApplication` Spring Boot 配置，Stop 旧 PID `27367`，确认进程退出且 TCP `9999` 释放，然后 Start。新 PID `40105` 已监听 `9999`，验收结束时再次核对仍为该进程监听。没有使用 Maven、java -jar、Docker 或 startup 启动后端，没有改动现有后端源码或配置。

[重启证据摘要](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-live-backend.json)。摘要来自本轮 IDEA MCP 状态检查，未保存运行配置中的环境变量。

### 真实验证内容

- 真实登录现有 Vue `8888` 和 React `5173` 页面，使用当前本地联调账号；未 Mock 任何业务 API。
- 各端导入一份本端表单格式的 JSON，模板包括独立标记、中文段落和 `{{process.name}}`。导入后通过页面选择分组、当前账号为管理员、上传测试图标。审批节点设为“发起人自己”，不引用其他环境人员。
- 通过页面原发布流程提交，捕获 `/process/create` 实际请求中的 name 与 printTemplate；响应 HTTP 200、code=0。
- 刷新流程管理页后重新查询详情，再打开“打印模板”弹窗。详情接口模板、专用 `/process/printTemplate/{flowId}` 响应均与原 JSON 中 HTML **逐字一致**，编辑器正文也保留标记、中文及变量文本。
- 最终在新浏览器上下文中重新登录，只读再次打开同一流程模板，排除仅靠前端内存或未刷新的编辑器状态判断成功。
- 此轮使用 e2e 框架的**真实浏览器确定性驱动**，没有调用在线 Agent 模型，也不是动作缓存回放。登录密码通过 credentials Secret 句柄传入，trace/video 关闭；未使用底层截图绕过 Secret 限制。

| 端 | 测试流程 | flowId | 发布与重开证据 | 新会话最终核验 |
| --- | --- | --- | --- | --- |
| Vue | V印模板101 | P20261030MACP1 | [发布请求/响应](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-live-vue-4/evidence/result.json)、[模板重开](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-live-vue-6/evidence/result.json) | [最终证据](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-live-vue-final/evidence/result.json) |
| React | R印模板101 | P20261030RRFZI | [完整链路](/Users/lengleng/work/dev1227/pigx-ui-react/tests/agent-e2e/.e2e/transfer-live-react-2/evidence/result.json) | [最终证据](/Users/lengleng/work/dev1227/pigx-ui-react/tests/agent-e2e/.e2e/transfer-live-react-final/evidence/result.json) |

专用模板接口最终均返回 HTTP 200/code=0，两个编辑器文本分别为：

```text
PRINT-TEMPLATE-V印模板101   /   PRINT-TEMPLATE-R印模板101
真实后端持久化验收
流程：{{process.name}}
```

### 各轮结果与归因

通过/失败/未执行仅统计当轮唯一选中用例；各轮 flaky=0、interrupted=0，自动重试=0。只读续验通过不掩盖之前用例失败。

| 端 | 轮次 | 通过/失败/未执行 | 总耗时 | 退出码 |
| --- | --- | --- | --- | --- |
| vue | [transfer-live-vue-1](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-live-vue-1/report.json) | 0/1/0 | 0.65s | 1 |
| vue | [transfer-live-vue-2](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-live-vue-2/report.json) | 0/1/0 | 34.79s | 1 |
| vue | [transfer-live-vue-3](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-live-vue-3/report.json) | 0/1/0 | 34.81s | 1 |
| vue | [transfer-live-vue-4](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-live-vue-4/report.json) | 0/1/0 | 17.13s | 1 |
| vue | [transfer-live-vue-5](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-live-vue-5/report.json) | 0/1/0 | 13.64s | 1 |
| vue | [transfer-live-vue-6](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-live-vue-6/report.json) | 1/0/0 | 4.32s | 0 |
| vue | [transfer-live-vue-final](/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e/.e2e/transfer-live-vue-final/report.json) | 1/0/0 | 4.16s | 0 |
| react | [transfer-live-react-1](/Users/lengleng/work/dev1227/pigx-ui-react/tests/agent-e2e/.e2e/transfer-live-react-1/report.json) | 0/1/0 | 32.07s | 1 |
| react | [transfer-live-react-2](/Users/lengleng/work/dev1227/pigx-ui-react/tests/agent-e2e/.e2e/transfer-live-react-2/report.json) | 1/0/0 | 5.81s | 0 |
| react | [transfer-live-react-final](/Users/lengleng/work/dev1227/pigx-ui-react/tests/agent-e2e/.e2e/transfer-live-react-final/report.json) | 1/0/0 | 4.45s | 0 |

- Vue 1：测试尚未打开 app 就获取 page，未登录、未写入。
- Vue 2：导入草稿成功，但实际标签为“分组”，测试写成“流程分组”；保留同一草稿供续验。
- Vue 3：组织控件的原生 checkbox 为隐藏输入；改为点击其可见 label，未改产品逻辑。
- Vue 4：真实发布成功。后续计数把 6 个分组页签中的隐藏行也算入，改为只定位可见行。
- Vue 5：详情接口回读模板已逐字一致，但测试按按钮序号误点到“停用”确认框。**没有点击确认，没有发送停用操作**；之后改为定位导出按钮后的打印按钮。
- Vue 6：只读重开模板弹窗成功。Vue final：新会话再次验证模板及本次草稿已清理，成功。
- React 1：既有 React 测试账号配置无法登录，服务端提示用户名或密码错误；未创建数据。后续本功能配置改用同一后端已验证可用的 Vue 本地联调账号，凭据仍仅在运行时从本地环境文件读取，没有写入源码或报告。
- React 2：导入、补齐、发布、刷新回读、打开模板完整成功。React final：新会话再次只读核验成功。

### 副作用和清理状态

- 已发布并保留上述 2 个测试流程，未发起审批实例，未修改既有流程。
- 本次 Vue 导入草稿 `3d8719fcb09b55d6960dd0f7d64297d4`、React 导入草稿 `93e15575f4c1451038507038a0e6657f` 均由正常发布流程自动删除。最终设计草稿列表 total=3，本次两个测试标题均不在其中；未手动删除原有草稿。
- 两个流程各上传并引用一个测试 PNG 图标，均保留。对象文件名分别为 `4b6953a0cff642708477d72898c64f6b.png`、`858c98b0f5854cc6af7e3e5b97b53429.png`，路径记录在最终证据的 readback.logo 中。
- 后端保留运行状态。没有提交 Git、生产构建、发起流程或通知其他人员。

### 测试入口与复跑

两端各增加独立 `flow-transfer-live.config.ts` 和 `live/flow-transfer.e2e.ts`，不进入默认隔离套件。真实测试导入会产生真实草稿、发布会创建流程；已完成验收的流程应使用只读模式复查，不要再次创建。

在对应项目根目录，只读检查已发布流程（Vue 使用 V印模板101，React 使用 R印模板101）：

```sh
E2E_FLOW_LIVE_NAME=V印模板101 E2E_LIVE_VERIFY_ONLY=1 E2E_EVIDENCE_DIR=.e2e/transfer-live-check-new/evidence pnpm --dir tests/agent-e2e test --config flow-transfer-live.config.ts --output .e2e/transfer-live-check-new
```

需要新一轮完整真实导入发布时，省略 `E2E_LIVE_VERIFY_ONLY`，设置新的、不超过 10 字的测试流程名及新输出目录；失败后已有草稿可设置 `E2E_LIVE_DRAFT_ID` 继续使用同一草稿。完整测试不会自动删除发布后的流程或图标。

新增 live 配置与用例的 ESLint、文件级 TypeScript、Prettier 检查通过；后端及两端前端的 `git diff --check` 通过。已有产品文件和用户未提交改动保留。
