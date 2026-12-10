# 本地未提交 I18N 改动逐项审查

> 本文保留修复前的审查记录；后续修复和复测见 [LOCAL-I18N-FIX.md](LOCAL-I18N-FIX.md)。

日期：2026-10-28。分支：ai-dev-next。对象为开始审查时的未提交修改，不代表所有历史改动出自本次会话。

## 结论

用户已确认验收标准为“相关页面完整英文可用”。据此本轮结论为 **不通过**；确认词条加载与部分控件正确不足以满足该标准。

14 个词典文件新增 59 条语言词条，包含 41 个逻辑键。34 个键存在直接调用，7 个没有当前源码调用。59 条中英对应完整，真实浏览器中全部 `te` 与 `t` 返回预期值，未发现新增语法、插值或明确翻译错义。**改动部分有实际价值，但不应整体视为国际化完成。**

7 个无调用键：`sysdict.delFlag`、`sysdict.tenantId`、`sysdict.inputIdTip`、`sysdept.importDingTalkBtn`、`sysmenu.deleteProtectedTip`、`sysmenu.deleteCascadeConfirm`、`table.inputDsNameTip`。它们仅补齐词典，不改善现有界面。部门钉钉按钮实际调用 `sysdept.syncDingTalkBtn`；菜单删除使用现有 `sysmenu.deleteDisabledTip` 与 `common.delConfirmText`。

Clarity 的 11 个新增标签均生效，但英文页面仍显示“过去 1 天/2 天/3 天”“导出 CSV”；截图还确认“总访问”、排名表头、单位为中文。Umami KPI 分支仍硬编码中文。此缺口在 HEAD 已存在，本次词条改动未引入、也未解决。不能把本次补词条等同于整页国际化。

## 配置与检查

- `x18n.config.ts` 的四类资源路径与现有词典组织对应；`el.**` 忽略依赖词条有合理性。全部增量运行时加载验证通过，没有发现本轮词条被本地合并覆盖。
- `pnpm exec x18n check --json` 退出 1：4 个 key-conflict，1124 个 unused-key，49 个 stale-translation。中英文各显示 7179/7179，这只是工具的词条覆盖统计，不是界面正确率。
- 冲突为两种语言的 `message.box.title` 和 `verify.complete`，相关定义已存在于 HEAD，属于既有基线。
- `i18n:check` 提供可复跑检查入口，但未加入现有 CI 门禁；添加脚本不等于 CI 已执行。
- `.npmrc` 的 save-exact、锁文件纳入 Git、vue-diff 固定版本、zod override、onlyBuiltDependencies 都超出纯词条补全。它们不是本次词条正确性的必要条件；建议作为独立依赖管理改动说明和验收。本轮没有重新安装或生产构建，不能证明全新安装链路。
- 新增词条都是普通文本，未新增 HTML、插值、请求、权限或删除保护逻辑，没有发现由这些词条引入的注入或越权路径；这不是全系统安全审计结论。
- 远程词条与租户缓存能覆盖同名本地值（src/i18n/index.ts）。本轮使用空业务远程词典隔离验证本地值，不代表每个真实租户都显示这些文本。

## 测试环境与边界

复用现有 e2e 0.19.0 / @e2e-dev/web 0.14.0 测试包，Chromium 153，1440×1000；通过 startup --frontend 启动 8888 前端，未启动或改动后端。独立虚构登录态，限定本机 /api/ 拦截，未知接口失败，业务请求只允许 GET，无真实数据写入。

逐键 1:1 完成的是静态调用追踪、双语对齐和真实浏览器 I18N 解析。实际业务交互覆盖路由、Clarity、部门导入、用户导入。其他键的错误提示、菜单首页设置、粉丝编辑、批量生成、Bean 任务表单尚未逐场景触发；不能把 59 条解析成功写成 59 个业务场景通过。

## 逐键对照

| 逻辑键 | 本轮新增语言 | 调用位置 | 运行时取值 | 页面交互覆盖 |
| --- | --- | --- | --- | --- |
| `clarity.browserDistribution` | en、zh-cn | src/views/tools/data/clarity.vue:387 | 通过 | 中英可见标签均通过；整页仍有中文 |
| `clarity.deadClickRate` | en、zh-cn | src/views/tools/data/clarity.vue:207 | 通过 | 中英可见标签均通过；整页仍有中文 |
| `clarity.deviceDistribution` | en、zh-cn | src/views/tools/data/clarity.vue:380 | 通过 | 中英可见标签均通过；整页仍有中文 |
| `clarity.distinctUsers` | en、zh-cn | src/views/tools/data/clarity.vue:189 | 通过 | 中英可见标签均通过；整页仍有中文 |
| `clarity.pageTitle` | en、zh-cn | src/views/tools/data/clarity.vue:395 | 通过 | 中英可见标签均通过；整页仍有中文 |
| `clarity.pagesPerSession` | en、zh-cn | src/views/tools/data/clarity.vue:195 | 通过 | 中英可见标签均通过；整页仍有中文 |
| `clarity.popularPages` | en、zh-cn | src/views/tools/data/clarity.vue:399 | 通过 | 中英可见标签均通过；整页仍有中文 |
| `clarity.rageClickRate` | en、zh-cn | src/views/tools/data/clarity.vue:213 | 通过 | 中英可见标签均通过；整页仍有中文 |
| `clarity.referrerUrl` | en、zh-cn | src/views/tools/data/clarity.vue:394 | 通过 | 中英可见标签均通过；整页仍有中文 |
| `clarity.scrollDepth` | en、zh-cn | src/views/tools/data/clarity.vue:201 | 通过 | 中英可见标签均通过；整页仍有中文 |
| `clarity.totalSessions` | en、zh-cn | src/views/tools/data/clarity.vue:183 | 通过 | 中英可见标签均通过；整页仍有中文 |
| `common.getDataFailed` | en、zh-cn | src/views/admin/system/dept/tree-view.vue:194 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `common.loadFailedText` | en、zh-cn | src/views/admin/system/menu/index.vue:447 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `common.no` | en、zh-cn | src/views/tools/message/webhook/sender.vue:34<br>src/views/home/widgets/components/sys-log.vue:29 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `common.noDataText` | en、zh-cn | src/views/home/widgets/components/sys-log.vue:29 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `common.refreshSuccessText` | en、zh-cn | src/views/admin/sensitive/index.vue:149 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `common.yes` | en、zh-cn | src/views/tools/message/webhook/sender.vue:33 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `fans.inputTagTip` | en | src/views/biz/mp/wx-account-fans/form.vue:32 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `fans.inputremarkTip` | en | src/views/biz/mp/wx-account-fans/form.vue:27 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `gen.inputModuleNameTip` | en | src/views/gen/table/batchGenDialog.vue:11 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `gen.inputPackageNameTip` | en | src/views/gen/table/batchGenDialog.vue:8 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `job.inputBeanNameTip` | en | src/views/tools/job-manage/form.vue:31 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `route.routeConfig` | en、zh-cn | src/views/tools/route/form.vue:2 | 通过 | 中英抽屉标题通过 |
| `sysdept.importDingTalkBtn` | en | **无引用** | 通过 | 无调用，不存在对应 UI 验收路径 |
| `sysdept.importDingTalkTip` | en | src/views/admin/system/dept/index.vue:53 | 通过 | 英文导入按钮/弹窗通过 |
| `sysdept.importWeChatBtn` | en | src/views/admin/system/dept/index.vue:33 | 通过 | 英文导入按钮/弹窗通过 |
| `sysdept.importWeChatTip` | en | src/views/admin/system/dept/index.vue:50 | 通过 | 英文导入按钮/弹窗通过 |
| `sysdict.delFlag` | en | **无引用** | 通过 | 无调用，不存在对应 UI 验收路径 |
| `sysdict.inputIdTip` | en | **无引用** | 通过 | 无调用，不存在对应 UI 验收路径 |
| `sysdict.tenantId` | en | **无引用** | 通过 | 无调用，不存在对应 UI 验收路径 |
| `sysmenu.currentHomePage` | zh-cn | src/views/admin/system/menu/index.vue:94 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `sysmenu.deleteCascadeConfirm` | en | **无引用** | 通过 | 无调用，不存在对应 UI 验收路径 |
| `sysmenu.deleteProtectedTip` | en | **无引用** | 通过 | 无调用，不存在对应 UI 验收路径 |
| `sysmenu.setHomePage` | zh-cn | src/views/admin/system/menu/index.vue:104<br>src/views/admin/system/menu/index.vue:520<br>src/views/admin/system/menu/index.vue:531 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `sysmenu.setHomePageConfirm` | zh-cn | src/views/admin/system/menu/index.vue:520 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `sysmenu.setHomePageFailed` | zh-cn | src/views/admin/system/menu/index.vue:531 | 通过 | 未逐场景触发；已做真实运行时取值验证 |
| `sysuser.importDingTalkBtn` | en | src/views/admin/system/user/index.vue:54 | 通过 | 英文导入按钮/弹窗通过 |
| `sysuser.importDingTalkTip` | en | src/views/admin/system/user/index.vue:143 | 通过 | 英文导入按钮/弹窗通过 |
| `sysuser.importWeChatBtn` | en | src/views/admin/system/user/index.vue:58 | 通过 | 英文导入按钮/弹窗通过 |
| `sysuser.importWeChatTip` | en | src/views/admin/system/user/index.vue:140 | 通过 | 英文导入按钮/弹窗通过 |
| `table.inputDsNameTip` | en | **无引用** | 通过 | 无调用，不存在对应 UI 验收路径 |

## 执行记录

所有轮次 retries=0。下列统计只包含本轮 selected 用例，不将其他文件因筛选被排除计为任务跳过。

| 轮次 | 通过 | 失败 | flaky / interrupted | 耗时 | 退出码 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| [local-i18n-baseline](.e2e/local-i18n-baseline/summary.md) | 0 | 3 | 0 / 0 | 1.23s | 3 | 前端启动进程退出，连接拒绝，环境失败 |
| [local-i18n-baseline-rerun](.e2e/local-i18n-baseline-rerun/summary.md) | 1 | 2 | 0 / 0 | 7.20s | 1 | 59 条解析通过；路由定位器歧义属于测试问题；Clarity 产品缺口 |
| [local-i18n-targeted](.e2e/local-i18n-targeted/summary.md) | 3 | 1 | 0 / 0 | 11.61s | 1 | 修正定位器，路由通过；新增部门/用户测试通过；Clarity 仍失败 |

确定性跨轮共有 4 个用例通过、1 个用例失败；不称为单轮全部通过。首次 3 个环境失败和定位器失败保留在原输出目录。

## 检查结果

- 14 个变更词典与 x18n.config.ts 的定向 ESLint：通过。
- Prettier check：4 个文件告警（form/en、dept/en、menu/en、menu/zh-cn）；逐一对 HEAD 内容执行相同格式化比较，均已有格式差异。未对产品文件格式化。
- git diff --check：通过。
- 未运行生产构建；未安装、升级依赖；未测试真实后端、远程租户覆盖、所有权限组合及移动视口。

建议保留 34 个有调用的键，7 个无调用键按清理候选单独决定；不要为了让新增键“有用”而改动业务功能。修复 Clarity 完整英文支持应覆盖硬编码文本及 Umami 分支。x18n 的既有冲突需要单独处理，不能把检查失败描述为通过。

## 在线 Agent 结果

模型 chatgpt.responses/gpt-6.1-sol，均使用 --no-cache 在线推理。供应商报告的 token 缓存比例不等于动作回放。

- [local-i18n-online](.e2e/local-i18n-online/summary.md)：1 通过，3 失败，0 flaky，0 interrupted，0 selected-skipped；耗时 426.40s，退出 1。
- [local-i18n-online-rerun](.e2e/local-i18n-online-rerun/summary.md)：2 通过，1 失败，0 flaky，0 interrupted，0 selected-skipped；耗时 219.51s，退出 1。

在线首轮路由通过；另 3 条因执行超过一分钟触发 `/admin/token/check_token`，而夹具只声明 `/auth/token/check_token`，最终请求断言失败。确认 trace 与请求记录后，将夹具改为实际运行请求路径。保留首轮报告和 `.e2e/local-i18n-audit/online-first/` 的请求快照。

定向复测部门、用户通过；Clarity 的全部 11 个英文标签通过，最终因 4 个中文按钮断言失败。在线合计是 **首轮 1 条通过，2 条复测通过，1 条产品缺口仍失败**，不能写成单轮全通过。

## 复跑

从 pigx-ui-vue 根目录执行（前端须已按 workspace 规则启动）。每次更换输出目录后缀以保留前次证据。

```sh
E2E_EVIDENCE_DIR=.e2e/local-i18n-baseline-new-evidence pnpm --dir tests/agent-e2e test specs/local-i18n-audit.e2e.ts --output .e2e/local-i18n-baseline-new --trace on
E2E_EVIDENCE_DIR=.e2e/local-i18n-online-new-evidence pnpm --dir tests/agent-e2e test:ai specs/local-i18n-audit.e2e.ts --grep 'route drawer|Clarity|import buttons' --no-cache --output .e2e/local-i18n-online-new --trace on
pnpm exec x18n check --json
```

当前 Clarity 失败是刻意保留的完整英文验收断言，产品未修前复跑仍应失败。

用例：[local-i18n-audit.e2e.ts](specs/local-i18n-audit.e2e.ts)；59 条增量快照：[local-i18n-changes.json](support/local-i18n-changes.json)；首次成功解析结果：[runtime-entries.json](.e2e/local-i18n-audit/runtime-entries.json)。

本轮新增 1 个测试文件、1 个词条快照、1 份报告及忽略目录下的运行证据，未修改产品代码、原有 I18N 文件或依赖配置。无真实业务数据副作用。现有前端开发服务保持运行。

最终复核：将增量快照移入 support 并支持独立证据目录后，[runtime-final](.e2e/local-i18n-runtime-final/summary.md) 1 条用例通过（59/59 取值断言），0 失败、跳过、flaky、interrupted，耗时 2.47s，退出 0。新增用例 ESLint、用例与快照 Prettier check、最终 git diff --check 均通过。原有产品改动未被本轮修改。
