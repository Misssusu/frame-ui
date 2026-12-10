# AITest 镜像配置

后端使用 `pigx` 的 `ai-dev-next` 分支，前端使用 React 仓库
`pig-dev-team/pigx-ui-shadcn` 的 `ai-dev-next` 分支。

## 发布入口

- 后端：`pigx/.github/workflows/aitest-acr.yml`，发布 `pigx-mysql:latest` 和 `pigx-gateway:latest`。
- 前端：`pigx-ui-react/.github/workflows/aitest-acr.yml`，发布 `pigx-ai-ui:latest`。
- 镜像前缀均为 `registry.cn-hangzhou.aliyuncs.com/vipmaxpro`。React 沿用前端镜像名，发布后部署端需要拉取新镜像并重建前端容器。
- React 和原 Vue 工作流会写入同一镜像标签；切换后只运行 React 前端工作流。

两个仓库均需配置 `DOCKER_USERNAME`、`DOCKER_PASSWORD` Actions secrets。
前端使用 npm 包 `pin-devtools@0.1.1`，无需私有仓库读取令牌或相邻源码目录。

## 容器约定

- React Nginx 提供静态资源，将 `/api/` 请求移除该前缀后代理到 `pigx-gateway:9999`。
- React 使用单体模式，业务服务前缀转换为 `/admin`，例如 `/api/admin/oauth2/token`。
- 后端上传文件目录为 `/data/local`，与 Dockerfile 的资源目录一致；需要持久化时挂载该目录。
- 数据库基础镜像与 `pigx/db/Dockerfile` 一致，使用 MySQL 8.0.32；服务名为 `pigx-mysql`，端口为 `3306`。
  镜像默认启用 `lower_case_table_names=1`，与单体编排一致，兼容 Quartz 的 `QRTZ_*` 表名。
  部署时使用 `MYSQL_ROOT_PASSWORD` 设置密码（与后端和 AI 数据源配置一致），使用 `MYSQL_ROOT_HOST=%` 允许后端容器连接，数据目录挂载到 `/var/lib/mysql`。
  从 SeekDB 切换时使用新的 MySQL 数据卷，旧数据卷不能直接复用。
- 数据库先执行 `db/0pigxx_boot.sql`，再执行 `db/init-data.sql`；后者是补充数据。
  不再预置 SeekDB 向量库；知识库使用前需配置受支持的向量库。
  已初始化的数据卷不会重新导入 SQL，新代码所需的表结构更新须另行迁移。

## 单体业务模块

`pom-aitest.xml` 决定演示镜像实际包含的业务；根 POM 参与编译的模块不会自动进入单体 JAR。
除认证、用户权限和 AI 业务外，演示版还包含以下模块。此配置不修改正常单体的 `pigx-boot/pom.xml`。

| 功能 | 依赖模块 | 运行约定 |
| --- | --- | --- |
| 审批工作流、首页任务统计和常用流程 | `pigx-flow-biz` | 包含 Flowable 引擎；业务表来自初始化 SQL，引擎表按 Flowable 配置管理 |
| 移动端内容与页面管理 | `pigx-app-server-biz` | 使用 `app_*` 业务表 |
| 微信公众号管理 | `pigx-mp-platform` | 管理接口包含在单体中；调用微信接口仍需配置公众号凭据 |
| 支付管理 | `pigx-pay-platform` | 管理接口包含在单体中；交易与回调仍需配置支付渠道 |
| 代码生成 | `pigx-codegen` | 使用 `gen_*` 业务表；生成业务代码前需配置目标数据源 |
| Quartz 定时任务 | `pigx-daemon-quartz` | 使用初始化 SQL 中的 `QRTZ_*` 表，沿用模块的 JDBC 调度配置 |

以下服务不直接加入演示单体：

- `pigx-report-platform` 带独立的 `token` 鉴权过滤器，需要单独配置部署及访问入口。
- `pigx-monitor`、`pigx-xxl-job-admin` 是独立管理服务；`pigx-daemon-elastic-job` 的任务运行依赖其配套配置。
- `pigx-register` 和响应式 `pigx-gateway` 属于微服务基础设施，演示单体不使用；镜像名 `pigx-gateway` 实际承载 `pigx-boot`。

因此，单体模块已包含不等于外部平台已配置，也不代表独立服务的菜单入口可以直接使用。

修改这些配置不会自动发布。需将对应仓库的代码推送到指定分支后，手动触发各自的工作流。
