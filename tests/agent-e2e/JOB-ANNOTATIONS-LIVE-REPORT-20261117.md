# 注解任务真实 Agent E2E 报告

日期：2026-11-17。任务工作区 `/Users/lengleng/orca/workspaces/dev1227/b-scheduler`，分支 `codex/b-scheduler`，保留已有未提交改动。

## 环境与边界

- 本任务单体后端：`http://127.0.0.1:9999/admin`，使用工作区 `./startup.sh --backend` 构建并在 Terminal 中运行 `java -jar`。
- Vue：`http://127.0.0.1:8888`，通过 `./startup.sh --frontend` 启动；React：`http://127.0.0.1:5173`，复用已确认属于本工作区的开发服务。
- 两端页面：`/#/tools/job-manage/index`。MySQL：local `127.0.0.1:3306/pigxx_boot`。
- `e2e@0.21.3`、`@e2e-dev/web@0.15.3`、Node 22.22.3、Chromium。模型沿用已配置的 `gpt-6.1-sol`（ChatGPT OAuth），在线运行使用 `--no-cache`，未升级依赖。
- 真实登录、真实任务与日志 API，无业务接口 mock。登录、准备任务、查询断言和清理由确定性代码执行；在线 Agent 操作立即执行及确认、打开日志和执行详情。不是完整新增表单或所有任务管理功能的回归。
- 为避免执行业务逻辑，临时注入四个仅处理合成数据的注解处理器，源码保留在 [fixtures/job-annotations](fixtures/job-annotations/README.md)。处理器覆盖有参和无参方法，不操作订单等业务数据。

## 覆盖

| 场景                       | 后端预期                                   | 页面预期                         | 执行范围                   |
| -------------------------- | ------------------------------------------ | -------------------------------- | -------------------------- |
| `R.ok`，带 JobContext 参数 | SUCCESS，保存 code=0、msg、data 和业务日志 | 详情出现返回结果及 E2E_RESULT_OK | Vue / React，确定性 + 在线 |
| `R.failed`，无参           | FAILED，保存 code=1、msg、data             | 详情显示 E2E_BUSINESS_FAILED     | Vue / React，确定性 + 在线 |
| 返回 null，无参            | FAILED，resultJson=null                    | 详情显示“任务未返回 R 结果”      | Vue / React，确定性 + 在线 |
| 抛异常，无参               | FAILED，保留异常                           | 详情显示 E2E_THROWN_EXCEPTION    | Vue / React，确定性 + 在线 |

每条用例还断言：处理器已注册、仅产生一条 MANUAL 执行日志；完整 JSON 的状态码、消息和数据标记符合预期；最后只清理本次唯一前缀的测试任务和日志。

## 执行结果

| 轮次                 | 通过 / 失败 / 未执行 | 耗时      | 报告                                                                                                     |
| -------------------- | -------------------- | --------- | -------------------------------------------------------------------------------------------------------- |
| Vue 确定性真实联调   | 4 / 0 / 0            | 21.68 秒  | [.e2e/annotation-vue-baseline-20261117/summary.md](.e2e/annotation-vue-baseline-20261117/summary.md)     |
| React 确定性真实联调 | 4 / 0 / 0            | 11.90 秒  | [.e2e/annotation-react-baseline-20261117/summary.md](.e2e/annotation-react-baseline-20261117/summary.md) |
| Vue 在线 Agent       | 4 / 0 / 0            | 291.25 秒 | [.e2e/annotation-vue-online-20261117/summary.md](.e2e/annotation-vue-online-20261117/summary.md)         |
| React 在线 Agent     | 4 / 0 / 0            | 195.35 秒 | [.e2e/annotation-react-online-20261117/summary.md](.e2e/annotation-react-online-20261117/summary.md)     |

四轮均退出码 0，`retries: 0`，flaky、interrupted、skipped 均为 0。Vue 在线 25 次模型调用，React 在线 26 次模型调用；输出中 cached 百分比为供应商输入 token 缓存，不是动作回放。Vue 异常场景一次 Agent 操作耗时约 160 秒，但最终正常完成，没有超时或复测。

每轮对应 `.e2e/annotation-*-evidence/*.json` 保存返回结果、异常、Agent/驱动边界和清理断言，16 份均 `cleaned=true`。数据库复核本次注解场景残留执行日志为 0。

## 调整与检查

- 本次为 `pigxx_boot.pigx_job_log` 新增 `result_json MEDIUMTEXT`，未删除或重建表，未修改已有业务数据。
- 为现有 `support/job-live.ts` 增加可选 React 登录分支，默认 Vue 行为保持不变；新增专用配置和 4 条结果契约用例。
- 类型检查发现旧隔离 fixture `makeLog` 缺少新增的 `resultJson` 字段，已补齐，复查通过；这是测试 fixture 问题，没有据此修改产品行为。
- 本轮用例及相关 helper 的 TypeScript、ESLint、Prettier 检查通过；相关仓库 `git diff --check` 通过。未执行前端生产构建。
- 未覆盖微服务网关转发、跨服务认证、其他数据库或真实业务处理器。没有发现本轮范围内的产品缺陷。

## 最终运行状态

测试后已移除临时 boot 处理器源码，并通过工作区 `./startup.sh --backend` 重新构建、启动成功。最终 JAR 已核验不含 `JobAnnotationE2eHandlers`；后端 PID `80535` 监听 `9999`，启动脚本已确认应用就绪。Vue `8888` 与 React `5173` 开发服务均保持运行。

## 复跑

先按 [测试处理器准备说明](fixtures/job-annotations/README.md) 构建本地测试 JAR。账号通过现有安全文件提供；在 `pigx-ui-vue/tests/agent-e2e` 执行：

```sh
export E2E_CREDENTIALS_FILE=/path/to/existing/local-credentials.env

E2E_EVIDENCE_DIR=.e2e/annotation-vue-next-evidence pnpm test --config job-annotations-live.config.ts --output .e2e/annotation-vue-next
E2E_MODEL_ID=gpt-6.1-sol E2E_EVIDENCE_DIR=.e2e/annotation-vue-ai-next-evidence pnpm test:ai --config job-annotations-live.config.ts --no-cache --output .e2e/annotation-vue-ai-next

E2E_JOB_UI=react E2E_BASE_URL=http://127.0.0.1:5173 E2E_EVIDENCE_DIR=.e2e/annotation-react-next-evidence pnpm test --config job-annotations-live.config.ts --output .e2e/annotation-react-next
E2E_MODEL_ID=gpt-6.1-sol E2E_JOB_UI=react E2E_BASE_URL=http://127.0.0.1:5173 E2E_EVIDENCE_DIR=.e2e/annotation-react-ai-next-evidence pnpm test:ai --config job-annotations-live.config.ts --no-cache --output .e2e/annotation-react-ai-next
```

两个真实目标串行运行，使用独立输出目录，不覆盖本轮证据。测试后移除临时复制的 boot 源码，并使用 `./startup.sh --backend` 再次正常构建启动。
