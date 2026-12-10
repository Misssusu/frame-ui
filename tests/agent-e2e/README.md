# 管理端 Agent E2E

独立使用 `e2e 0.23.1` / `@e2e-dev/web 0.16.0`。本套件默认测试本机 `http://127.0.0.1:8888`，真实 Vue 页面，全部 `/api/` 接口隔离，未知接口使测试失败；不用于真实后台联调。

测试数据全部虚构，独立浏览器会话，不读取个人登录态。

```sh
cp tests/agent-e2e/.env.example tests/agent-e2e/.env.local
pnpm --dir tests/agent-e2e install --frozen-lockfile
pnpm --dir tests/agent-e2e browser:install
pnpm --dir tests/agent-e2e test specs/flow-version.e2e.ts
pnpm --dir tests/agent-e2e test:ai specs/flow-version.e2e.ts --no-cache
```

使用现有 ChatGPT 订阅授权，AI 模式默认使用 `gpt-6.2-sol` 的 超快档（`ultrafast`），可在本包 `.env.local` 或 shell 环境变量中设置 `E2E_MODEL_ID` 覆盖模型，前端地址用 `E2E_BASE_URL` 覆盖；`.env.local` 只加载本目录配置，已有 shell 环境变量优先。缺少授权时运行 `pnpm --dir tests/agent-e2e login`，在浏览器完成授权；用 `pnpm --dir tests/agent-e2e models` 核对可用模型。凭据由框架维护，不能提交到 Git。

本包不负责服务启停。需要时按 workspace `.agents/LOCAL-RUN.md` 使用 `startup --frontend`；不启动后端，不执行生产构建。
