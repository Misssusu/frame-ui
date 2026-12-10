# 网关敏感数据脱敏验收（2026-11-07）

结论：本轮覆盖的主要业务链路通过。真实页面保存、刷新回读、真实网关阻断以及 DeepSeek JSON/SSE/结构化正文/工具参数还原均取得运行证据。首轮存在失败，不能表述为一次全绿，也不代表全部输入组合均被覆盖。

## 环境与执行方式

- 工作区：`/Users/lengleng/orca/workspaces/dev1227/pig-work脱敏传输`。
- 后端：当前工作区打包的 `pigx-boot.jar`，PID 34578，`http://127.0.0.1:9999/admin`，MySQL `pigxx_boot`、Redis DB 0。
- 前端：当前工作区 Vite，`http://127.0.0.1:8889`，单体模式；保留其他工作区的 8888 服务。启动复用 startup 脚本，仅临时副本调整工作区、状态目录和端口。
- 真实账号：admin，租户 1；凭据未写入测试源码或报告。
- 网关真实模型：`deepseek-flash`；浏览器 Agent：`chatgpt.responses/gpt-6.1-sol`。
- E2E 0.21.3 / @e2e-dev/web 0.15.3。真实业务 API 没有 mock。登录、刷新和断言由驱动完成；打开节点、切换开关、填写词表、保存由 Agent 完成。

## 结果与证据

| 场景 | 结果 | 关键证据 |
| --- | --- | --- |
| 页面开启脱敏、填写词表、保存 | 通过 | 在线 Agent 4 次动作，真实 PUT 保存与 GET 回读 |
| 刷新后配置一致 | 通过 | 页面开关、词表断言通过 |
| 页面配置驱动网关凭证阻断 | 通过 | HTTP 400，`masking_credential_blocked` |
| 敏感工具参数字段名 | 通过 | HTTP 400，`masking_sensitive_protocol_field` |
| 未支持图片输入 | 通过 | HTTP 400，`masking_unsupported_input` |
| 普通 JSON 回答还原 | 首轮失败，调整输出上限后通过 | `a0af9f25-30c2-490d-b98b-fee0efd82b26`，手机号/邮箱/自定义词精确还原 |
| SSE 回答还原 | 通过 | `2279c0d6-905a-4db2-97ae-8c5794beb1df`，正文还原并收到 `[DONE]` |
| json_object 普通 JSON | 通过 | `e99152a8-8134-4394-9c0f-994873a5540e`，内嵌 JSON 可解析，含引号和反斜杠的值一致 |
| json_object SSE | 通过 | `ee86de30-b902-4412-8ae4-c5ae97fdfb59`，同上且完成事件完整 |
| 工具调用参数还原 | 强制工具选择失败，auto 模式通过 | `10deda6f-63a3-4487-a017-81a3abc5d4e7`，返回 capture 参数 JSON，company 与合成原文一致 |
| 原配置恢复 | 通过 | 最终版本 16；除 version 外逐字段与测试前一致，脱敏关闭、词表为空 |

真实响应还原与脱敏审计命中数均已核对；真实网关发往上游的原始 HTTP body 未抓包。外发不含原文的确定性证据来自既有 HttpServer 模拟上游测试，不能把真实响应还原等同于已抓取外发包。

## 各轮结果

- 定向后端回归：13 项，0 失败、0 错误、0 跳过。包含外发内容检查、跨 SSE 分片及交错工具还原、json_object/json_schema × JSON/SSE 四组合、敏感输入阻断、取消资源释放、租户策略与版本冲突。
- 浏览器确定性首轮：1 失败。测试点击到 Element Plus 隐藏 input，属于定位问题；调整为可见 switch 容器后复测 1 通过（4.30 秒）。未修改产品组件。
- 在线 Agent 首轮：1 通过，36.66 秒、8 次模型调用。
- 将测试登录改为独立从环境变量获取后，最终在线 Agent 复跑：1 通过，26.61 秒、8 次模型调用，无 flaky/skipped/interrupted。两轮均使用 `--no-cache`；供应商输入 token 缓存不属于动作回放。
- 实际网关功能共覆盖上表 8 种请求场景，最终均有成功/预期阻断证据；普通 JSON 和工具调用的首轮失败详见下节。

## 失败归因及边界

1. 首轮普通 JSON 使用 `max_tokens=160`，返回 502 `upstream_unavailable`；日志记录 MaskingException 和 `response_failed`（请求 `bbf9be14-3e95-47a6-a982-4863d2186f6e`）。使用相同长度占位符直接请求上游，复现 `finish_reason=length`、占位符被截断；提高为 1024 后真实网关 JSON/SSE 均成功。首轮原始上游响应未保存，故不能断言其唯一原因；确定存在低预算截断导致失败关闭的情况。
2. 强制指定 capture 工具返回上游 400。直接上游诊断明确返回 `Thinking mode does not support this tool_choice`；改为 `auto` 后工具参数还原通过。这是所用模型的参数限制。
3. 本轮未验证真实 json_schema、多租户并发隔离、全部凭证/个人信息格式、完整附件保护和极端性能。json_schema 与策略租户边界有本轮模拟上游/服务测试覆盖。
4. 后端原有异步向量初始化与操作日志保存异常仍出现在运行日志中；本轮网关验收不证明所有 AI 附属服务正常。未修改这些无关模块。

## 副作用与文件

仅新增本功能 E2E 配置和用例，未修改业务实现。开发服务生成的 auto-imports.d.ts 路径变化已还原。ESLint、Prettier、两仓库 `git diff --check` 通过。

临时配置每轮通过版本校验恢复；最终版本 16，实际字段与开始时一致。真实测试产生调用审计、用量统计及配置版本记录，未删除。前后端保持运行。临时登录 token、用户详情与厂商详情文件已清理；报告只保留合成测试数据。

主要产物：

- `.e2e/masking-live-baseline/summary.md`：首轮定位失败。
- `.e2e/masking-live-baseline-r2/summary.md`：确定性复测。
- `.e2e/masking-live-agent/summary.md`：在线 Agent 首轮。
- `.e2e/masking-live-agent-final/summary.md`：最终在线 Agent。
- `/tmp/pigx-masking-review/masking-focused.log`：13 项后端回归。
- `/tmp/pigx-masking-live/results.json`、`results-r2.json`、`structured-results.json`、`tool-auto-results.json`：真实网关各轮结果。
- `/tmp/pigx-masking-live/final-cleanup.json`：最终逐字段恢复校验。

## 复跑

先通过安全环境变量设置 `E2E_LIVE_USERNAME`、`E2E_LIVE_PASSWORD`。当前用例限定本地租户 1、初始脱敏关闭且词表为空；从前端环境文件读取同款 AES-CFB 登录参数，测试完成恢复原策略。需要服务及可用 ChatGPT 授权。

```bash
cd pigx-ui-vue/tests/agent-e2e
E2E_BASE_URL=http://127.0.0.1:8889 \
E2E_MASKING_EVIDENCE=/tmp/gateway-masking-cleanup.json \
pnpm exec e2e run --config gateway-masking-live.config.ts \
  --output .e2e/masking-live-baseline-new

E2E_AGENT=1 E2E_MODEL_ID=gpt-6.1-sol \
E2E_BASE_URL=http://127.0.0.1:8889 \
E2E_MASKING_EVIDENCE=/tmp/gateway-masking-agent-cleanup.json \
pnpm exec e2e run --config gateway-masking-live.config.ts \
  --no-cache --output .e2e/masking-live-agent-new
```
