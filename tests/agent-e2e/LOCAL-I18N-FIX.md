# I18N 修复与复测

日期：2026-10-28。针对 [审查报告](LOCAL-I18N-AUDIT.md) 的确认问题实施最小修复，保留原有未提交依赖配置。

## 修改

- 删除 7 个无调用的完整键及对应两种语言定义；其他命名空间中的同名字段保留。
- 补齐 Clarity/Umami 日期、指标、单位、表头、图表中心、加载状态、可访问名称、导出按钮和 CSV 表头；日期选项和数字格式随语言变化。
- 补齐代码生成页面的数据源选择及批量生成弹窗的菜单选择、路由提示、路径校验提示；校验字段名称不再固定为组件初始化时的语言。
- 删除被后续模块覆盖的 message.box.title 与 verify.complete 重复定义，保留实际使用的定义；未改动加载和合并算法。
- 更新原有 Agent E2E，用页面可见全文断言替代仅检查按钮，补充 Umami、加载状态、代码生成弹窗和真实下载产物验证。

## 检查与边界

- x18n check：退出 0，0 错误，1166 警告（1117 unused-key、49 stale-translation）；两种语言均无缺失/空值。历史警告未批量清理。
- 改动文件定向 ESLint 除 gen/table/index.vue 的既有 console.log 外通过；该语句在 HEAD 同样存在，本轮未改动。没有把该文件的检查写为通过。
- 未执行生产构建，未提交 Git，未修改后端和真实数据。代码生成同步接口也被隔离，不会写入真实数据库。
- 仍保留后端返回的自定义消息及业务数据，不擅自翻译或覆盖服务端内容。真实租户远程词条覆盖未测试。
- 1440×1000 下已有悬浮助手会遮住统计页导出按钮中心；自动点击失败有 trace。该布局问题未在本轮 I18N 修复中修改，导出内容另在更高视口验证。

## 复跑

```sh
E2E_EVIDENCE_DIR=.e2e/local-i18n-fix-new-evidence pnpm --dir tests/agent-e2e test specs/local-i18n-audit.e2e.ts --output .e2e/local-i18n-fix-new --trace on
E2E_EVIDENCE_DIR=.e2e/local-i18n-fix-online-new-evidence pnpm --dir tests/agent-e2e test:ai specs/local-i18n-audit.e2e.ts --grep 'Clarity|analytics|generator' --no-cache --output .e2e/local-i18n-fix-online-new --trace on
pnpm i18n:check
```

在线使用 chatgpt.responses/gpt-6.1-sol，无动作回放；供应商 token 缓存不算动作回放。每次复跑更换目录以保留原记录。

## 实际执行记录

仅统计 selected 用例；所有轮次 flaky、interrupted、selected-skipped 均为 0，重试次数为 0。

| 轮次 | 通过 | 失败 | 耗时 | 退出码 |
| --- | --- | --- | --- | --- |
| [local-i18n-fix-baseline](.e2e/local-i18n-fix-baseline/summary.md) | 7 | 1 | 20.13s | 1 |
| [local-i18n-fix-targeted](.e2e/local-i18n-fix-targeted/summary.md) | 3 | 1 | 38.71s | 1 |
| [local-i18n-fix-generator](.e2e/local-i18n-fix-generator/summary.md) | 1 | 0 | 3.12s | 0 |
| [local-i18n-fix-export](.e2e/local-i18n-fix-export/summary.md) | 1 | 1 | 5.68s | 1 |
| [local-i18n-fix-export2](.e2e/local-i18n-fix-export2/summary.md) | 0 | 1 | 32.79s | 1 |
| [local-i18n-fix-export3](.e2e/local-i18n-fix-export3/summary.md) | 1 | 0 | 4.30s | 0 |
| [local-i18n-fix-online](.e2e/local-i18n-fix-online/summary.md) | 3 | 1 | 375.02s | 1 |
| [local-i18n-fix-online-final](.e2e/local-i18n-fix-online-final/summary.md) | 1 | 0 | 15.14s | 0 |

归因：代码生成首次定位器匹配隐藏 option，随后夹具遗漏单体模式重写后的 /admin/table/page；修正夹具后通过。下载首次调用旧版 waitForDownload 的签名不正确，修正后复现悬浮助手遮挡。最终仅导出步骤采用 1440×1200，并由驱动触发定时下载，在线 Agent 仍负责语言切换。原始失败记录完整保留。

确定性测试跨轮覆盖 8 个场景全部通过（原始保留词条 52/52、路由、部门导入、用户导入、Clarity、Umami、加载态、代码生成页面/弹窗）。在线为首轮 3 条通过、Clarity 1 条定向复测通过，不是单轮 4 条全部通过。

最终两轮实际下载的 CSV 都已读取，内容精确为 `URL,Visits`；空业务数据用于验证表头，未验证生产数据完整性。

本轮修改文件的定向格式检查及 git diff --check 通过。仍有上述历史 ESLint 基线、x18n 警告和悬浮助手遮挡问题；不能据此宣称整个应用所有页面已完成国际化。

产物：[local-i18n-fix-export3 CSV](.e2e/local-i18n-fix-export3/results/local-i18n-audit-local-i18n-clarity-11-labels-12252e3ed0030acd/attempt-1/downloads/001-clarity-top-pages-2026-10-28.csv)。

产物：[local-i18n-fix-online-final CSV](.e2e/local-i18n-fix-online-final/results/local-i18n-audit-local-i18n-clarity-11-labels-12252e3ed0030acd/attempt-1/downloads/001-clarity-top-pages-2026-10-28.csv)。
