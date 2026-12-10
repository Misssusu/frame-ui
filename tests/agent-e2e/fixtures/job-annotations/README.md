# 注解任务真实联调处理器

`JobAnnotationE2eHandlers.java` 只处理合成数据，提供 `R.ok`、`R.failed`、`null`、抛异常四种返回路径。它不是正式业务代码。

在当前任务父工作区准备本地测试 JAR：

```sh
cp pigx-ui-vue/tests/agent-e2e/fixtures/job-annotations/JobAnnotationE2eHandlers.java pigx/pigx-boot/src/main/java/com/pig4cloud/pigx/JobAnnotationE2eHandlers.java
./startup.sh --backend
```

确认启动成功后，移除这一个临时复制的源码文件（不要恢复或删除其他已有改动）。本地运行的测试 JAR 仍包含这些处理器，下一次正常 `startup.sh --backend` 清理构建后不再包含。不要发布本次测试 JAR。

已有数据库需要 `pigx_job_log.result_json`；MySQL 使用 `MEDIUMTEXT`。测试不自动修改数据库结构。

从 `pigx-ui-vue/tests/agent-e2e` 运行 `job-annotations-live.config.ts`。通过 `E2E_CREDENTIALS_FILE` 指向现有安全环境文件（包含 `E2E_LIVE_USERNAME/PASSWORD` 或 `VITE_PREVIEW_USERNAME/PASSWORD`），不在用例中写入账号密码。

默认目标为 Vue `http://127.0.0.1:8888`；React 使用 `E2E_JOB_UI=react E2E_BASE_URL=http://127.0.0.1:5173`。两端复用同一个真实测试入口，按目标串行执行。新增测试任务由真实 API 准备；立即执行、确认和日志详情由确定性驱动或在线 Agent 操作。每条用例清理自己创建的任务与日志。
