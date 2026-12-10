# 包容网关：真实联调与 PIGX 代码审查

结论：**不通过**。已确认缺陷 2 项（均为 P1）；规范阻塞 0 项；非阻塞建议 2 项（React 同步、定向格式整理）；候选未核实 0 项。未覆盖组合见验证限制。业务源码未修改。

## 审查范围与环境

- 后端：`/Users/lengleng/work/dev1227/pigx`，`b982714e1^ → b982714e1875632fde3338bc69f27052cad98a9d`。
- Vue：`/Users/lengleng/work/dev1227/pigx-ui-vue`，`23caf0a06^ → 23caf0a0675d417f63809ec83ddc376a6fca7c04`。
- 文档：`/Users/lengleng/work/dev1227/pig-docs`，`bbe576c^ → bbe576c2bcd8dc22171bd971674d7c8ede5a7567`。
- 意图依据：用户提供的 `handoff-flow-multimatch.md`，包含单选/多选、兜底、隐藏优先级、嵌套、TO_START 收回全部执行流；TO_NODE 明确不改。
- 后端通过 IDEA MCP 执行 Stop → 确认旧进程和端口释放 → Start → 端口验证。旧 PID `40105`，新 PID `51573`，Java 监听 `9999`。前端复用 `http://127.0.0.1:8888`。
- 测试：Node `22.22.3`、`e2e 0.19.0`、`@e2e-dev/web 0.14.0`、Chromium，串行、重试 0；在线模型 `chatgpt.responses/gpt-6.1-sol`，关闭动作缓存。
- `pigx-boot/pom.xml` 原有未提交改动保留；没有提交、推送或回复工单。
- 快照：[snapshot.json](/tmp/pigx-multimatch-review-20261030/snapshot.json)。本轮测试文件和报告不混入待审功能提交。

## 已确认缺陷

### MM-01 / P1 / 错改：TO_START 漏掉当前新执行流，普通单选也会继续后续审批

位置：`pigx-flow/pigx-flow-biz/src/main/java/com/pig4cloud/pigx/flow/support/tasks/ApproveServiceTask.java:104-110`。

复现：并行 a、b 同时待办 → a 拒绝并驳回发起人 → 重提 → 同意新 a。预期只剩 b；实际出现 **after 和 b**，后续审批提前开始。

新增普通单选复现：a 驳回后实际为 `after + root`，预期只有 `root`；无需重提就已错误进入后续节点。实例 `b5ddb5ff-d434-11f1-85f2-de4417f7111f`，流程 `包容8821293`。证据：[singleReject/result.json](.e2e/multimatch-ui-recheck/evidence/singleReject/result.json)。因此不是仅限多选/并行的新功能边界，而是既有单路径 TO_START 的回归。

首轮并行实例：`b3503f25-d432-11f1-85f2-de4417f7111f`。证据：[parallel/result.json](.e2e/multimatch-ui-baseline/evidence/parallel/result.json)。

根因：页面配置为“发起人自己”的单人审批，生成的 BPMN 仍使用多实例结构。多实例审批完成时，Flowable 在当前命令中删除旧 scope 并创建新 execution，随即执行同步 `ApproveServiceTask`。新增的 `createExecutionQuery().parentId(...).list()` 只查询数据库，漏掉尚未持久化的当前新 execution。迁移结束后，该流继续到汇聚点；重新提交后的 a 与这个旧令牌合并，提前创建 after。

反证复核：独立 reviewer 核对本地 Flowable 8.0.0 源码。`MultiInstanceActivityBehavior:268-274` 新建 execution；`ExecutionQueryImpl:1052` → `MybatisExecutionDataManager:231-238` → `DbSqlSession:251-263,282-288` 不合并命令内新增执行流。原 `moveActivityIdTo` 使用缓存感知的执行树查询。本轮日志显示旧 `b49edf86…` 在 root 已建立后仍进入 `gw_merge_gateway`，并在重提后与新 a 合并。

修复方向：使用 Flowable 已有的缓存感知执行树能力，确保迁移包含当前 `DelegateExecution` 且排除已删除 scope；不能仅用普通数据库执行流查询代表“全部执行流”。

### MM-02 / P1 / 漏改：被收回分支的业务审批记录没有结束

位置：`ApproveServiceTask.java:110`；关联 `ProcessNodeRecordServiceImpl.java:51-59`、`ProcessNodeRecordAssignUserServiceImpl.java:87-107`、`FlowProcessEventListener.java:286`、`TaskServiceImpl.java:366-369`。

复现：多选 a、b 同时待办 → a 拒绝并驳回发起人 → 重提 → 同意 a → 同意新 b。新 b 仍显示待办，但接口返回 **code=1，当前审批环节已结束，无法继续操作**。

首轮实例：`ab7cebca-d432-11f1-85f2-de4417f7111f`；失败 taskId：`ad55cb0a-d432-11f1-85f2-de4417f7111f`。证据：[reject/result.json](.e2e/multimatch-ui-baseline/evidence/reject/result.json)。

根因：新迁移逻辑取消旧 b，但事件监听器没有处理对应取消事件，旧节点和参与人业务记录仍为活动状态。重提复用旧节点记录，参与人服务因“该用户已参与”拒绝为新 taskId 建记录，监听器忽略失败；之后审批接口找不到该新任务的活动 assignment，拒绝操作。

反证复核：独立 reviewer 对照前后实现、业务服务及本轮运行 SQL，确认旧 nodeRecordId `2116068215297650689` 被复用，新 taskId 未建立参与记录。这与 MM-01 的令牌残留是两个独立问题。

修复方向：取消执行流时，经现有 Service/Mapper 同步结束该轮节点及参与记录；重提创建新的审批轮次。不要绕过审批记录校验。

运行日志摘录：[rejection-runtime-evidence.log](/tmp/pigx-multimatch-review-20261030/rejection-runtime-evidence.log)。

## 两条首要红线

### A3 复用优先

- 生产代码没有新增工具类、手写方法、hook 或组件。`Node.multiMatch` 沿用 Lombok DTO；网关创建复用 Flowable `InclusiveGateway` / `ExclusiveGateway`；兜底复用 `NodeExpressionStrategyFactory.handleDefaultBranch`。
- `handleRejection` 的执行流查询与迁移复用 Flowable API；工程内 `TaskServiceImpl:1114-1128` 也使用同类迁移。复用本身合规，但其调用时点不同，不能据此认为生命周期语义正确（MM-01）。
- 前端复用 `el-switch`、`el-tooltip` 和原有 `v-model`/emit；没有手写 toggle 或通用状态工具，因此不需新增 `useToggle` 包装。
- 新增测试的 `setUp/tearDown`、8 个测试方法、`tree/branch/approval/submit/complete/task/activeTaskKeys` 为领域用例与 fixture；集合、引擎、事务、断言分别复用 JDK、Flowable、Spring、AssertJ，没有新增业务框架。
- 搜索范围：当前 flow 模块、公共工具、现有迁移调用、Vue workflow/stores/请求层、React workflow 消费者。没有确认的造轮子 POLICY。

### A5 性能与阻塞

- `buildExclusiveGatewayNode`：低频发布时构造两个网关，无新增数据库/网络调用，规模随设计节点数增长。
- `handleRejection`：低频驳回路径，新增一次按实例 parentId 限定的查询，集合规模为该实例执行分支数，无全表遍历、N+1 或外部阻塞调用。实际问题是生命周期和状态一致性，不伪装成性能问题。
- Vue 开关事件：每次点击修改一个布尔字段并沿用现有 emit/深层监听；没有新增监听器、定时器、并发请求或生命周期资源。隐藏优先级为条件渲染。
- 测试方法只在测试运行；H2 创建/关闭与业务请求线程无关。
- 没有进行大规模流程压力测试，不能扩展为任意规模性能保证。

## 范围与跨端契约

| 意图 | 对应实现及结论 |
| --- | --- |
| 单选/多选开关、优先级显示 | Vue `nodeWrap.vue:42-71`，真实设计器和发布回读已验证 |
| 缺失/false 保持单选 | `Boolean.TRUE.equals`，真实 single 场景及引擎测试验证 |
| 多条命中、全不命中兜底 | 成对包容网关与原条件表达式工厂，真实 multi/one/fallback 验证 |
| 空分支、嵌套 | 真实 empty/nested 验证；没有人为新增嵌套限制 |
| TO_START 收回并支持重提 | 失败，MM-01、MM-02 |
| 导入导出 | 保留未知 JSON 字段；现有透传单测 1 条通过 |
| SQL 与版本快照 | `multiMatch` 保存在既有 `process` / 节点 JSON 内；模块 SQL 与单体 SQL 已有 JSON 容器，无新增列需求 |
| 文档 | 3.4.4 描述了开关与 TO_NODE 限制；TO_START 的承诺暂时与实际失败不符，随缺陷一并修正/验证 |

React 同名设计器没有 `multiMatch` 开关，`process-designer.tsx:310-313` 仍无条件显示条件分支优先级。按审查技能只读使用双端行为比较及 Tailwind/VueUse 参考：建议后续同步，避免在 React 编辑多选流程时误读其含义。本次交接明确实现范围为 Vue，此项作为非阻塞建议，不自动扩展到 React 实现。

## 验证边界与尚缺证据

- 全部真实联调用例使用真实后端，没有业务 API mock。
- 导入 fixture、管理员与图标配置由确定性浏览器驱动完成；在线轮次由 Agent 点击多选开关、发起提交和审批确认，确定性断言核对请求、返回码及后台任务集合。
- 查询接口用于独立核对状态；首轮重提通过真实 `resubmitTask` API；定向复测改为页面“我的发起 → 重新提交”，reject/parallel 均再次失败，排除了 API 驱动重提与页面重提不一致的可能。
- H2 引擎测试 **8/8 通过**；补充 `ApproveServiceTaskTests`、`TaskServiceImplTests`、`ProcessNodeRecordServiceImplTests` **13/13 通过**；前端透传单测 **1/1 通过**。引擎测试 `ModelUtilMultiMatchTests:230-234` 去掉事件监听器、任务监听器、多实例配置，不能替代真实链路验收。
- 首轮完整确定性 UI 联调 **6 通过 / 2 失败 / 0 跳过**，耗时 93.43 秒；定向页面复测 **1 通过 / 3 失败 / 0 跳过**，耗时 51.17 秒，其中普通单选驳回为新增覆盖。两轮都未设置自动重试。
- 定向复测同时验证了多选开关关回单选时恢复优先级、再打开可正常发布。仅采集主题 DOM 样式，未进行像素截图验收，不能据此宣称视觉对比度通过。
- 前期 4 轮单条脚本调试失败分别为：ARIA 属性定位、上传 input 匹配不唯一、fixture 名称超长、发布后路由预期错误；修正测试后 API 发起/审批基线 1 条通过，再进入完整 UI 轮次。各轮目录保留，不能算成产品缺陷或隐去失败。
- Vue ESLint 6 个错误均在父提交已存在；两个文件 Prettier 检查父提交也失败。后端定向格式检查：`Node.java` 父提交也失败；`ModelUtil.java` 与新增引擎测试本轮失败。业务格式未自动修改，非行为问题单列。
- 不执行生产构建。TO_NODE、多人会签组合、历史版本跨发布实例、任意规模压力及所有主题/屏幕组合没有穷尽；这些不能写成已通过。

## 运行命令

从 `/Users/lengleng/work/dev1227/pigx-ui-vue/tests/agent-e2e` 执行：

```sh
E2E_EVIDENCE_DIR=.e2e/multimatch-ui-baseline/evidence pnpm test --config flow-multimatch-live.config.ts --output .e2e/multimatch-ui-baseline
E2E_EVIDENCE_DIR=.e2e/multimatch-online/evidence pnpm test:ai --config flow-multimatch-live.config.ts --no-cache --output .e2e/multimatch-online
```

再次执行时使用新的输出目录，避免覆盖本次证据。

后端定向命令（`pigx/pigx-flow/pigx-flow-biz`）：

```sh
mvn -o test -DskipTests=false -Dtest=ModelUtilMultiMatchTests
```

前端单测（`pigx-ui-vue`）：

```sh
node --test src/views/flow/group/flowTransfer.spec.cjs
```

## 本轮状态

在线首轮 8 项：5 通过、1 产品失败、2 模型过载失败；耗时 786.14 秒（13 分 6 秒），退出码 3。`--no-cache` 关闭动作回放；报告中的供应商 token 缓存不等于动作回放。定向在线重试完成：1 通过、1 失败、7 跳过，耗时 211.72 秒，退出码 1。详细状态见下表。

新增测试 TypeScript 定向检查通过；测试源码已限定文件格式化。业务实现快照复核未变化。


## 覆盖表与最终结果

所有场景均为真实后端，无接口隔离。页面开关与发布请求保存 `multiMatch`，通过详情接口回读；页面发起/审批请求与任务集合一一对应。

| 场景 | 预期界面 / 后端副作用 | 确定性 UI | 在线 Agent |
| --- | --- | --- | --- |
| 多条件命中 `multi` | 多选隐藏优先级；a+b 并行，全部完成后仅一个 after | 首轮与定向复测通过 | 首轮模型过载；定向复测通过 |
| 只命中一条 `one` | 仅 a；完成后 after | 通过 | 首轮通过 |
| 全不命中 `fallback` | 仅 other；完成后 after | 通过 | 首轮通过 |
| 单选兼容 `single` | 优先级保留；同时满足也只走 a | 通过 | 首轮通过 |
| 空命中分支 `empty` | 空分支直达汇聚，等待 a 后只走一次 after | 通过 | 首轮通过 |
| 嵌套 `nested` | 外层多选+内层条件，a+b1 完成后一个 after | 通过 | 首轮通过 |
| 多选驳回 `reject` | 收回全部分支、页面重提后新 a+b 可完成 | 两轮均失败：新 b 无法审批（MM-02） | 首轮模型过载；定向复测同样返回 code=1（MM-02） |
| 并行驳回 `parallel` | 重提后须等新 a+b 均完成 | 两轮均失败：提前 after+b（MM-01） | 首轮复现同一失败 |
| 普通单选驳回 `singleReject` | 驳回后仅 root，不能出现后续审批 | 新增复测失败：after+root（MM-01） | 未另跑；已有真实页面请求和任务集合证据 |

已完成既定 8 场景和新增 1 个回归场景的判定；3 个失败场景归为 2 个 P1 根因。跨轮结果不是单轮全部通过。没有 flaky、interrupted 或 skipped 被计入通过。

### 各轮报告

| 输出目录 | 通过 | 失败 | 跳过 | flaky | interrupted | 耗时秒 | 退出码 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| [multimatch-baseline](.e2e/multimatch-baseline/summary.md) | 0 | 1 | 7 | 0 | 0 | 7.20 | 1 |
| [multimatch-baseline2](.e2e/multimatch-baseline2/summary.md) | 0 | 1 | 7 | 0 | 0 | 3.54 | 1 |
| [multimatch-baseline3](.e2e/multimatch-baseline3/summary.md) | 0 | 1 | 7 | 0 | 0 | 16.90 | 1 |
| [multimatch-baseline4](.e2e/multimatch-baseline4/summary.md) | 0 | 1 | 7 | 0 | 0 | 36.74 | 1 |
| [multimatch-baseline5](.e2e/multimatch-baseline5/summary.md) | 1 | 0 | 7 | 0 | 0 | 9.74 | 0 |
| [multimatch-ui-baseline](.e2e/multimatch-ui-baseline/summary.md) | 6 | 2 | 0 | 0 | 0 | 93.43 | 1 |
| [multimatch-online](.e2e/multimatch-online/summary.md) | 5 | 3 | 0 | 0 | 0 | 786.14 | 3 |
| [multimatch-ui-recheck](.e2e/multimatch-ui-recheck/summary.md) | 1 | 3 | 5 | 0 | 0 | 51.16 | 1 |
| [multimatch-online-retry](.e2e/multimatch-online-retry/summary.md) | 1 | 1 | 7 | 0 | 0 | 211.72 | 1 |

在线重试的 reject 在点击最后一个审批确认后由 Agent 报告失败；同时捕获的真实 `completeTask` 响应为 `code=1`，所以归因为产品失败，不仅依据 Agent 自述。

在线定向复测逐项状态：

- 包容网关真实联调：multi：passed。
- 包容网关真实联调：one：skipped。
- 包容网关真实联调：fallback：skipped。
- 包容网关真实联调：single：skipped。
- 包容网关真实联调：empty：skipped。
- 包容网关真实联调：nested：skipped。
- 包容网关真实联调：reject：failed。
- 包容网关真实联调：parallel：skipped。
- 包容网关真实联调：singleReject：skipped。

### 真实数据与清理

[测试数据清单](.e2e/multimatch-data-inventory.csv) 记录各轮名称、flowId、实例及结束时阶段。清单共 27 次场景执行，其中可回查 24 个已发布测试定义、23 个已发起实例。测试仅操作本轮独立命名数据，未清理用户原有数据。发布成功后由应用自动删除相应设计草稿；调试失败草稿、发布定义、流程历史、失败/环境中断实例和测试图标均保留，未执行额外删除。

### 复审记录与交付

- 初审与独立反证复核：MM-01、MM-02 均确认。
- 未执行业务修复，因此没有“修复通过”或第二轮业务变更审查结论。
- 交付仅新增本报告、`flow-multimatch-live.config.ts`、`live/flow-multimatch.e2e.ts`；运行产物位于忽略的 `.e2e/`。
- 功能提交文件内容哈希复核一致，三个仓库 `git diff --check` 无告警；新测试文件 `git diff --no-index --check` 无告警。
- 新测试定向 TypeScript 检查及 Prettier 检查通过。前端未执行生产构建。
- 快照与独立复核日志保存在 `/tmp/pigx-multimatch-review-20261030/`；初轮测试源码留有副本，后续仅增加页面重提、单选驳回和开关往返验证。

定向复测命令：

```sh
E2E_EXTRA_UI=1 E2E_EVIDENCE_DIR=.e2e/multimatch-ui-recheck/evidence pnpm test --config flow-multimatch-live.config.ts --grep '：(multi|reject|parallel|singleReject)$' --output .e2e/multimatch-ui-recheck
E2E_EVIDENCE_DIR=.e2e/multimatch-online-retry/evidence pnpm test:ai --config flow-multimatch-live.config.ts --grep '：(multi|reject)$' --no-cache --output .e2e/multimatch-online-retry
```
