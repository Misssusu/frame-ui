# AIO 冷启动前后端真实联调

日期：2026-11-17。当前工作区 A2A；用户已明确授权停止 workrag 的 8888/9999 服务并切换。

## 范围

| 场景 | 预期界面 | 请求与副作用 | 边界 |
| --- | --- | --- | --- |
| 既有测试用户登录 | 进入 AI 助手 | 真实 OAuth 登录 | 真实后端 |
| Agent Skills 超级模式 | 开关选中、发送一次 | chat/create、真实 SSE；新增测试聊天记录 | 真实后端 |
| 冷启动与工具执行 | 回复精确标记 | AIO/OpenCode 冷启动；Node/Python 运行；浏览器打开本地 data 页面 | 不读取业务文件、不访问外部网站 |
| 在线 Agent 操作 | 选择场景、勾选开关、输入发送 | 与确定性用例共享断言，关闭动作缓存 | 登录由凭据驱动，不向模型提供密码 |

本次不覆盖并发、取消、容量淘汰和压力测试。浏览器为沙箱内浏览器；页面操作 Agent 使用测试框架浏览器。

## 环境

后端 A2A/pigx，当前分支 codex/aio-opencode；前端 A2A/pigx-ui-vue，当前分支 codex/A2A。保留已有未提交改动。后端使用 startup.sh --backend 构建重启；前端使用 startup.sh --frontend，在 Terminal 中保持运行。未执行前端生产构建。

测试工具 e2e 0.21.3 / @e2e-dev/web 0.15.3；在线模型沿用已配置的 ChatGPT gpt-6.1-sol。使用既有两名专用测试用户，凭据仍仅在本机临时文件中。

## 运行记录

首次前端脚本就绪后进程退出，确定性首轮 APP_UNREACHABLE，未登录或发送。原始输出保留在 .e2e/aio-cold-baseline-20261117。随后在 Terminal 通过同一脚本启动前端，重新核对 HTTP 200。


| 轮次输出目录 | 通过 | 失败 | flaky / interrupted / skipped | 耗时秒 | 退出码 |
| --- | ---: | ---: | --- | ---: | ---: |
| aio-cold-baseline-20261117 | 0 | 1 | 0 / 0 / 0 | 0.78 | 3 |
| aio-cold-baseline-retest-20261117 | 1 | 0 | 0 / 0 / 0 | 33.91 | 0 |
| aio-cold-online-20261117 | 0 | 1 | 0 / 0 / 0 | 85.24 | 1 |
| aio-cold-baseline-final-20261117 | 1 | 0 | 0 / 0 / 0 | 11.95 | 0 |
| aio-cold-baseline-ui-20261117 | 1 | 0 | 0 / 0 / 0 | 12.41 | 0 |
| aio-cold-online-retest-20261117 | 1 | 0 | 0 / 0 / 0 | 57.81 | 0 |

确定性复测累计 3 次通过。在线首轮 1 条失败，修正测试断言后定向复测 1 条通过；不是单轮全部通过。在线两轮均 --no-cache、retries=0，分别 9 次模型调用；复测显示的 14% cached 为供应商输入 token 缓存，不是动作回放。

在线首轮工具已真实成功，终态 status=1/error=null。失败原因是 SSE 同时包含模型的执行前说明和最终标记，旧断言把聚合文本当成仅有最终回复。仅对新工具验证分支调整为：结尾是唯一精确标记、终态成功、三个工具输出标记必须独立成行、助手消息区域实际显示标记。原“不调用工具”分支继续要求全部回复严格等于标记。浏览器 evaluate 的既有 void 返回值补为 null，以满足当前框架 JsonValue 类型约束。业务代码未因本轮测试修改。

## 运行态与冷启动

- 前端 http://localhost:8888，PID 40768，cwd 为 A2A/pigx-ui-vue。
- 后端 http://localhost:9999/admin，PID 40134，cwd 为 A2A/pigx/pigx-boot/target；已观察 Started PigxBootApplication。
- 已核对运行 JAR 内 AioAgentRuntime.class 与本次编译产物字节一致。
- 两个用户的首次真实冷启动分别 **19.363 秒、17.272 秒**。分阶段日志见 [startup-phases.log](aio-cold-start-20261117/startup-phases.log)。后续复测复用各自容器，不计作新冷启动。
- 实际容器配置保留 DISABLE_CODE_SERVER/JUPYTER、关闭 VNC 组、VNC_SERVER_PORT=-1，使用无头 Chrome；浏览器所需虚拟显示保留，容器 no-new-privileges 保留。配置证据不含 token。
- 本次验证 Node、Python、浏览器打开本地 data 页面和读取标题；截图及文件传输已在前一轮 Java 集成验证，本轮页面用例不宣称覆盖附件或下载。

## 边界、警告与副作用

- 首次前端启动被启动会话退出影响，改在 Terminal 中执行同一 startup.sh --frontend 后持续可达。
- 既有专用测试账号的最近聊天记录查询返回 403，头像请求 /apinull 返回 404；不影响本轮发送、工具执行和回复显示。未修改测试角色或业务权限；历史查询和头像不计为通过。
- 既有两名测试账号复用，没有新建账号。共新增 5 条可识别测试聊天记录，详见 [created-records.json](aio-cold-start-20261117/created-records.json)，保留未删除。
- 两个业务测试容器由后端正常管理，按空闲回收策略回收；持久卷保留。未手动删除业务容器或历史数据。
- 本轮仅修改既有 a2a-multiuser.e2e.ts 并保存报告/证据。单文件 TypeScript 检查、Prettier 检查、前后端 git diff --check 均通过。

## 复跑命令

从 A2A/pigx-ui-vue 执行。需保留本机既有凭据文件，报告不含密码或 token。输出目录改为新的名称，避免覆盖证据。

```sh
A2A_ACCOUNTS_FILE=/tmp/a2a-e2e-20261113/login-credentials.json \
A2A_SEND=1 A2A_BROWSER_PROBE=1 A2A_OUTPUT_DIR=/tmp/a2a-browser-rerun \
E2E_TELEMETRY_DISABLED=1 \
pnpm --dir tests/agent-e2e exec e2e run --config a2a-live.config.ts \
  --grep '用户 1' --output .e2e/aio-cold-new-baseline

A2A_ACCOUNTS_FILE=/tmp/a2a-e2e-20261113/login-credentials.json \
A2A_SEND=1 A2A_BROWSER_PROBE=1 A2A_OUTPUT_DIR=/tmp/a2a-browser-online-rerun \
E2E_AGENT=1 E2E_MODEL_ID=gpt-6.1-sol E2E_TELEMETRY_DISABLED=1 \
pnpm --dir tests/agent-e2e exec e2e run --config a2a-live.config.ts \
  --grep '用户 2' --no-cache --trace retain-on-failure --output .e2e/aio-cold-new-online
```

[在线复测报告](../.e2e/aio-cold-online-retest-20261117/summary.md) · [首轮失败 trace](../.e2e/aio-cold-online-20261117/results/a2a-multiuser-a2a-2-8cdab248e5001087/trace.md) · [轮次统计](aio-cold-start-20261117/rounds.json)
