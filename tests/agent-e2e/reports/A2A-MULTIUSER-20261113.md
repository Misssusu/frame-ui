# A2A 多用户、多容器真实测试

日期：2026-11-13。当前结论：现有服务的双用户真实并发、两用户在线 Agent 页面发送，以及最新源码容器管理类的真实 Docker 集成都已取得通过证据；发现超级模式回答未落库的问题。最新容器管理代码尚未部署进正在运行的后端，完整最新版浏览器链路仍未验收。

## 环境与版本边界

- 待测源码：`/Users/lengleng/orca/workspaces/dev1227/A2A/pigx`，分支 `codex/A2A`。已有 A2A 迁移未提交改动全部保留，本轮未改业务代码。
- 后端：9999，PID 24987，cwd 为该 worktree 的 `pigx-boot/target`。运行 JAR 修改时间 14:00:52，当前 `AgentContextManager.java` 修改时间 14:35:22。
- JAR 内 `AgentContextManager`、`DockerAgentRuntime`、`AgentExecutionFacade` 与当前 target/classes 不同。运行容器使用临时目录，没有新代码的 owner/kind 标签。真实测试结果仅适用于现有运行包。
- 与落库问题相关的 `SkillsChatRule`、`AiChatServiceImpl`、`PigxChatModelListener`，包内字节码与当前 target/classes 相同。
- Vue：`http://127.0.0.1:8888`，PID 49114，cwd `/Users/lengleng/work/dev1227/pigx-ui-vue`。
- Docker Engine：`http://127.0.0.1:2375`，`/_ping` 返回 200，已有镜像 `pigx-dsh-a2a:0.1.43`。
- 测试工具：`e2e 0.21.3`、`@e2e-dev/web 0.15.3`，按 worktree 原有锁文件离线安装。在线 Agent 为主工作区既有配置 `chatgpt.responses/gpt-6.1-sol`，通过框架登录查询确认可用。业务页面选择 `deepseek-flash`。
- 本地 MySQL：`127.0.0.1:3306/pigxx_boot`。运行后端 Redis 使用本机 DB 5，与连接指南默认 DB 0 不同；只刷新了本次两个测试用户的 `user_details` 缓存。
- 未启动、重启或生产构建任何服务。worktree 启动与 AGENTS.md 主工作区限制冲突，仍等待例外授权。

## 已执行覆盖

| 场景 | 结果 | 证据及边界 |
| --- | --- | --- |
| 当前源码已有 A2A 测试 | 13 通过，0 失败/错误/跳过 | Maven 4.766 秒；Docker/API 为模拟，不是真实容器 |
| 两个独立账号登录 | 接口通过；页面修正测试配置后 2 通过 | 真实用户、真实 OAuth、独立浏览器上下文 |
| 在线 Agent 打开 AI 助手页面 | 2 通过 | 关闭动作缓存，4 次模型调用，22.68 秒；不含真实发送 |
| 两用户同时调用超级模式 | 2 个请求成功 | 实际 `/admin/chat/create` → SSE → A2A → Docker → 模型；没有业务 API mock |
| 同时运行的业务容器 | 观察到 2 个 | 排除 `-upload` 初始化容器；独立 named volume、独立 network |
| 回答关联与串流 | 2 个正确独立标记，成功终态 | 聚合 SSE 的 message 增量后判断；不能用整段原始 SSE 搜索完整标记 |
| 容器缺少 token | 2/2 返回 401 | 对两个本次测试容器分别检查 |
| 容器交叉 token | 2/2 返回 401 | 使用另一个测试容器的 token 请求 `tasks/get`；未输出 token |
| 容器运行约束 | 2 个均符合 | `1000:1000`、只读根文件系统、`CapDrop=ALL`、`no-new-privileges` |
| 回答持久化 | 失败 | 成功的 A2A 回合仍为 `answer_text=NULL`、`llm_flag=0` |
| 最新源码的双用户并发、同用户忙时拒绝、容量拒绝、容器复用、会话键区分、交叉 token、owner 标签 | 1 条真实集成用例通过 | 显式启用的 `AgentMultiUserLiveTests`；真实 Docker、A2A 和默认模型；不经过 Spring/HTTP 登录 |
| 容量淘汰、取消隔离、崩溃恢复、跨租户、压力测试 | 未做完整真实验收 | 现有模拟覆盖与本次实测不能代替这些边界 |

双用户并发耗时分别约 27.1 秒和 16.8 秒。两个请求发起时间相差约 1 ms；模型实际执行了请求中的 `sleep 10` 命令，然后返回各自标记，没有要求读写业务文件。双容器观察及回答见 [并发证据](a2a-20261113/concurrent-evidence.json)，鉴权与运行约束见 [容器证据](a2a-20261113/container-auth.json)。这些结论不包含网络逃逸测试、跨租户复现或压力性能结论。

## 确认的问题：超级模式回答未写入聊天记录

复现：两个用户分别以 `datasetId=-12` 发起真实任务；SSE 返回标记和 `agentInfo.status=1`、`error=null`，页面也显示完整答案。随后按本次用户名/会话查询 `ai_chat_record`，问题记录已经存在，但回答字段仍为空、模型使用标志仍为未使用。

例如记录 `2121161941791969281`、`2121161941787774978` 为并发 API 回合；`2121162836210520065`、`2121162869379076098` 为真实页面回合。见 [数据库核对](a2a-20261113/persisted-records.json)。

当前调用路径：`SkillsChatRule.process` → `AgentExecutionFacade.execute` → `AgentMessageMapper.toDto`，返回流本身没有调用聊天记录保存。`AiChatServiceImpl.chatList` 聚合回答后只调用 `mem0MemoryService.remember`。普通聊天的 `saveRecord` 调用位于 `PigxChatModelListener`，A2A 远端模型执行没有走该普通模型监听器链路。

影响：数据库历史恢复无法取得这些回答；LLM 使用状态也不正确。浏览器本地会话显示成功不等于后端历史完整。本轮只测试，没有修复此业务问题。

## 测试准备与失败归因

- 初始普通用户角色返回空菜单，两账号在浏览器登录后无法进入系统。新增本次专用的最小菜单角色，并刷新本次账号缓存后解决；未改普通用户角色。
- 初始断言选择了隐藏 textarea，已改为实际显示的聊天 textbox。
- Element Plus combobox 的输入元素被选中项覆盖，直接点击失败；确定性操作改为实际 wrapper。
- 页面收到终态后关闭原生 EventSource，导致读取完整响应体偶发 `ERR_ABORTED`。改为在测试浏览器旁路监听真实 EventSource 的 message 事件，不伪造响应、不重发业务请求。一次错误使用 fetch 监听的诊断也保留在报告目录。
- 在线 Agent 曾把全局“超级助手”误认为目标“AI 助手”。这属于操作偏差，不归为 A2A 产品失败；后续固定路由，将 Agent 操作限定在场景切换、开关和发送。

所有首轮、诊断、定向复测和在线结果分别存入 `tests/agent-e2e/.e2e/a2a-*20261113/`，没有用重试覆盖旧报告。具体轮次汇总在下方最终结果中更新。

## 测试账号与副作用

用户已授权创建测试账号。新增 `a2ae2e1113a`、`a2ae2e1113b`，均属于租户 1、部门 1，普通用户角色另加专用角色 `760000020261113001`。专用角色仅绑定菜单 9700、9760（AI大模型 → AI 助手）。未授予管理员角色。

账号、角色、聊天记录和 Agent 测试资源暂时保留，未删除原有数据。账号密码仅写入本机权限 0600 的 `/tmp/a2a-e2e-20261113/login-credentials.json`；运行凭据文件另外包含临时 token，不提交仓库。未在本报告写入密码或 token。浏览器/API 测试对应的容器和 volume 由当前运行后端管理，本轮未手工干预；独立 JUnit 集成用例的两个容器、两个 volume、两个 network 已回收，逐个 Docker API 查询均为 404。最终数据库保留 8 条本次测试聊天记录，全部 `answer_text=NULL`。

## 复跑入口

从 `/Users/lengleng/orca/workspaces/dev1227/A2A/pigx-ui-vue/tests/agent-e2e` 执行。运行前应明确待验收后端版本、已有账号和业务副作用，临时凭据文件可能过期。

```sh
# 页面确定性真实发送
A2A_ACCOUNTS_FILE=/tmp/a2a-e2e-20261113/accounts.json \
A2A_SEND=1 A2A_OUTPUT_DIR=/tmp/a2a-e2e-rerun \
E2E_TELEMETRY_DISABLED=1 \
pnpm exec e2e run --config a2a-live.config.ts --output .e2e/a2a-rerun-baseline

# 在线轮额外设置 E2E_AGENT=1 和已授权的 E2E_MODEL_ID，并添加 --no-cache。
# 本次沿用主工作区测试包 .env.local 中的 E2E_MODEL_ID；不在测试源码里固定覆盖模型。

# 两用户同时调用接口；账号文件需包含当前有效 token
A2A_ACCOUNTS_FILE=/tmp/a2a-e2e-20261113/accounts.json \
A2A_OUTPUT_DIR=/tmp/a2a-runtime-rerun A2A_VERSION_LABEL=填写实际运行版本 \
node live/a2a-runtime.mjs
```

后端已执行命令（cwd 为 A2A/pigx）：

```sh
mvn -pl pigx-aigc/pigx-aigc-biz -DskipTests=false \
  -Dtest=AgentContextManagerTests,DockerAgentRuntimeTests,AgentExecutionFacadeTests,ScenarioInstructionRendererTests test
```

只新增测试配置、浏览器用例、后端真实集成用例、接口探测脚本及报告。未修改业务代码；前端新增脚本格式检查、接口脚本语法检查和两个目标仓库的 `git diff --check` 均通过。


## 最新源码真实容器集成结果

新增后端 `AgentMultiUserLiveTests`，只有 `PIGX_A2A_LIVE_TEST=1` 才运行。测试使用独立 JUnit 临时工作目录和 owner，直接实例化当前 `AgentContextManager`、`DockerAgentRuntime`、`A2aAgentClient`；唯一 mock 是本场景不调用的技能目录服务，Docker、A2A 客户端和模型都是真实依赖。

本轮将 `maxUsers` 设为 2，验证两名不同用户的容器与 volume 不同、两个 A2A 调用并发返回各自标记、忙用户不可重入、第三用户容量拒绝、释放后同用户复用原容器、不同聊天使用不同 conversationKey、容器 token 互不通用及 owner 标签。最后回收仅本用例创建的资源并核对删除结果。

首轮在 Java 17 编译阶段因测试使用了较新版本的 ExecutorService 自动关闭 API 而失败，未执行测试、未创建容器；改为显式关闭执行器后，1 条测试通过、0 失败/错误/跳过，测试耗时 18.02 秒，Maven 总耗时 23.697 秒。实际并发模型调用及复用检查约 12.44 秒。见 [最新代码与清理证据](a2a-20261113/current-runtime-evidence.json)。

```sh
# cwd: /Users/lengleng/orca/workspaces/dev1227/A2A/pigx
PIGX_A2A_LIVE_TEST=1 \
PIGX_A2A_LIVE_MODEL_FILE=/tmp/a2a-e2e-20261113/live-model.json \
mvn -pl pigx-aigc/pigx-aigc-biz -DskipTests=false -Dtest=AgentMultiUserLiveTests test
```

模型文件只保存在本机受限临时文件，取自本地租户 1 当前启用的默认 Chat 模型及其 provider；没有把凭据写入测试源码或报告。该测试提供了最新容器管理代码的真实运行证据，但不覆盖最新版本完整 HTTP 业务链、权限传播、附件链路和回答持久化。

## 在线真实发送最终结果

在线首轮 **1 通过、1 失败**；失败项固定目标路由后单独复测 **1 通过**，不是单轮全部通过。两轮都使用 `--no-cache`、`retries=0`。Agent 执行场景选择、开启超级模式、填写并发送；账号密码由框架 Secret 填写，最终版本的登录和目标页面导航由确定性驱动完成。

- 用户 2 首轮成功：13 次模型调用为首轮两用例合计，首轮总耗时 96.28 秒。
- 用户 1 定向复测成功：9 次模型调用，总耗时 87.02 秒。
- 两用户均验证真实 `/chat/create`、SSE HTTP 200、精确回答标记、`agentInfo.status=1`、无终态错误；没有 mock 业务接口。见 [用户 1](a2a-20261113/ui-user-1.json)、[用户 2](a2a-20261113/ui-user-2.json)。
- runner 显示的少量 cached token 属于模型供应方输入缓存，不是 Agent 动作回放。
- 各轮均无 flaky、interrupted、skipped。准备阶段和测试定位的失败记录保留，不能解释成产品全套一次通过。

### 全部浏览器轮次

| 输出目录 | 通过 | 失败 | 耗时（秒） |
| --- | ---: | ---: | ---: |
| `a2a-access-baseline-20261113` | 0 | 2 | 65.3 |
| `a2a-access-diagnostic-20261113` | 0 | 1 | 32.63 |
| `a2a-access-final-baseline-20261113` | 2 | 0 | 5.75 |
| `a2a-access-online-20261113` | 2 | 0 | 22.68 |
| `a2a-access-refreshed-20261113` | 0 | 2 | 15.43 |
| `a2a-access-retest-20261113` | 0 | 2 | 64.66 |
| `a2a-mode-discovery-20261113` | 0 | 1 | 33.71 |
| `a2a-mode-discovery-retest-20261113` | 1 | 0 | 4.22 |
| `a2a-ui-send-baseline-20261113` | 1 | 1 | 18.56 |
| `a2a-ui-send-eventsource-20261113` | 1 | 0 | 8.59 |
| `a2a-ui-send-online-20261113` | 1 | 1 | 96.28 |
| `a2a-ui-send-online-retest-20261113` | 1 | 0 | 87.02 |
| `a2a-ui-send-retest-20261113` | 0 | 1 | 99.92 |

所有目录均位于 `tests/agent-e2e/.e2e/`。机器可读汇总：[rounds.json](a2a-20261113/rounds.json)。
