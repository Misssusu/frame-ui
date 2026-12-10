# Vue AI 聊天附件回归测试

2026-11-26 在分支 `codex/chatui-upload-file-ref` 的自由对话页面执行。在线 Agent 的两个场景均通过。弹窗选择 TXT 的主路径与修改前提交 `647fb6ded` 发出了相同的上传、解析、创建消息请求。页面使用 http://127.0.0.1:8888/#/knowledge/aiChat/index ，浏览器为 Chromium，框架为 e2e 0.23.1 和 @e2e-dev/web 0.16.0。

| 场景 | 界面及请求证据 |
| --- | --- |
| 弹窗上传并发送 | 选择 TXT 后只上传一次，点击确认才解析。解析中发送按钮禁用，解析完成后输入框恢复。发送请求携带一个附件，存储名、原名、URL、类型、大小均符合预期，发送后清空附件行。 |
| 粘贴、失败重试与移除 | 粘贴不支持的 ZIP 显示错误，上传请求为零。有效 TXT 从「上传中」切换到「解析中」。模拟解析失败后，再次粘贴会重新上传和解析。解析期间移除文件，再让旧解析返回成功，附件仍为空。随后发出的纯文字消息无 files 字段。 |
| 修改前后主路径对照 | 仅在独立测试浏览器中加载 HEAD 的 chat-input 与 chat-window，使用相同的聊天页、附件和接口响应。逐一比对两版的三个 POST 请求，顺序、次数、上传表单字段及内容、解析请求体和发送业务字段一致。对比仅忽略浏览器生成的 multipart 分隔符、消息时间和会话 ID。 |

## 审查修复后的验证

在支持图片的模型上，TXT 等待解析时添加了 PNG。两个文件各上传一次，只有 TXT 发出解析请求。解析期间发送按钮保持禁用。解析完成后，一条消息同时携带一个文档和一张图片，文件名、大小、类型与 URL 均已核对。

粘贴重试用例暂缓第二次上传响应，确认同名附件只出现一行，并且只显示「上传中」。恢复响应后切换到「解析中」，移除附件后只发送文字。

| 修复后轮次 | 通过 / 失败 | 耗时 | 退出码 | 本地结果目录 |
| --- | --- | --- | --- | --- |
| 确定性首轮 | 1 / 1 | 4.68 秒 | 1 | `attachment-fix-base` |
| 图片弹窗路径定向复测 | 1 / 0 | 3.18 秒 | 0 | `attachment-fix-picker` |
| 在线 Agent，关闭动作缓存 | 2 / 0 | 55.93 秒 | 0 | `attachment-fix-online` |

首轮图片用例调用了框架不支持的链式定位器。改用浏览器定位可见弹窗内的文件输入框后，定向复测通过。在线轮使用 `gpt-6.2-sol` 完成 4 个动作，共 10 次模型调用；图片选择和请求时序由驱动控制。三轮的 flaky、skipped、interrupted 均为零。

**本地证据位置**　文中运行结果、追踪和请求记录位于 `tests/agent-e2e/.e2e/`，由 Git 忽略。新检出可运行文末命令生成自己的报告。每个结果目录均包含 `report.json`，修复后的在线请求记录位于 `attachment-fix-online-evidence/`。

## 修复前的验证记录

| 轮次 | 通过 / 失败 | 耗时 | 退出码 | 报告 |
| --- | --- | --- | --- | --- |
| 确定性首轮 | 1 / 1 | 4.22 秒 | 1 | 首轮 `attachment-base/report.json` |
| 弹窗定向复测 | 1 / 0 | 2.51 秒 | 0 | 复测 `attachment-picker-retest/report.json` |
| 在线 Agent 首轮，关闭动作缓存 | 2 / 0 | 30.34 秒 | 0 | 在线 `attachment-online/report.json` |
| 修改前弹窗主路径对照 | 1 / 0 | 2.81 秒 | 0 | 对照 `attachment-head/report.json` |

四轮的 flaky、skipped、interrupted 均为零。确定性首轮中，弹窗文件名匹配到两个节点，唯一定位断言中止。当时的请求记录只有一次上传。复测调整了文件名可见性定位并匹配实际「确 认」按钮，保留请求次数和附件内容断言。详细诊断见失败追踪 `attachment-base/results/chat-attachment-7205d17f18b8b767/trace.md`。

在线使用 `gpt-6.2-sol` 推理，执行 4 个动作、10 次模型调用。Agent 打开文件弹窗、确认附件、点击发送和移除解析中的附件。驱动负责提供虚构文件、触发粘贴、输入文字以及控制和断言接口时序。两条用例共享确定性与在线断言。在线弹窗请求 `attachment-online-evidence/picker-requests.json` · 在线粘贴请求 `attachment-online-evidence/paste-requests.json` · 修改前弹窗请求 `attachment-head-evidence/picker-requests.json`

## 验证边界

上传及解析接口、文件类型和大小规则、消息附件结构均沿用原实现。界面行为有调整：解析时发送按钮明确禁用，父级发送与重新生成入口也会检查解析状态。移除正在解析的附件后，晚到的结果会被忽略。失败信息显示在附件行，可移除。本轮检查未发现以上两个场景的上传回归。

浏览器使用虚构账号和文件，拦截本地 /api 请求，未声明的请求会使测试失败。业务请求未写入真实后端，无需清理服务器数据。真实存储、解析服务输出、Agent Skills 多附件及大小边界仍未覆盖。

## 复跑

在 pigx-ui-vue 根目录执行。每轮使用单独输出目录以保留历史结果。

```sh
pnpm --dir tests/agent-e2e install --frozen-lockfile
E2E_EVIDENCE_DIR=.e2e/attachment-repeat-evidence pnpm --dir tests/agent-e2e test specs/chat-attachment.e2e.ts --output .e2e/attachment-repeat
E2E_EVIDENCE_DIR=.e2e/attachment-repeat-online-evidence pnpm --dir tests/agent-e2e test:ai specs/chat-attachment.e2e.ts --no-cache --output .e2e/attachment-repeat-online
```
