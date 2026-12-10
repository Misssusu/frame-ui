# ZVec 前后端联调报告 — 2026-11-03

> 资料已扩充为 `xinglan-service-v2`：12 条问答，通用文本 UTF-8 为 3780 字节（约 3.69 KiB）。TXT、JSON、客服 XLSX 已同步。保留原知识库数据，新增 11 条尚未导入或验证召回；下方历史通过记录仍仅对应首条基础样本。

## 统一测试资料（2026-11-03 21:48）

用户选择“统一资料文件和联调用例，保留现有知识库数据”。已新增 [统一资料说明](fixtures/zvec/README.md)、标准来源 `fixtures/zvec/knowledge.json`、通用文本 `general.txt`、客服导入文件 `customer-qa.xlsx`，均沿用已验证的 1 条星澜设备保修事实。XLSX 基于现有后端模板生成，表头为“问题”“答案”，已回读验证与 JSON/TXT 内容一致，无公式。

联调用例统一读取标准来源，并记录 materialId=`xinglan-warranty-v1`；按目标文档名定位切片，验证知识库模式、目标文档命中、标准答案和页面请求一致性。通用模式验证 content 包含答案，客服模式验证 metadata 的 answerText 包含标准答案且 content 为问题原文。未要求两种模式的 content 或分数相同。

- 确定性真实联调：2/2 通过，10.65 秒，退出码 0。[报告](.e2e/zvec-materials-baseline/summary.md)
- 在线 Agent：2/2 通过，33.29 秒，退出码 0；gpt-6.1-sol，8 次模型调用，关闭动作缓存。[报告](.e2e/zvec-materials-online/summary.md)
- 两轮 flaky/interrupted/skipped 均为 0；本轮没有失败重试。
- ESLint、Prettier、git diff --check 通过；资料链接和 JSON/TXT/XLSX 一致性检查通过。
- 复用原有两套知识库，未创建、更新、删除、重新入库或重建向量；未修改后端和前端产品代码。客服在线用例仍走手动问答资料语义，本轮没有执行 Excel 上传测试。
- 本次新增 4 个资料文件，并调整已有联调用例及本报告；保留之前的后端修复和其他未提交文件。

## 后续修复：客服问答召回（2026-11-03 21:27）

用户仅授权修复客服召回问题。本项已修复并通过复测；下面保留的首次测试失败记录不代表修复后的状态。前端本地向量库入口仍未调整。

- `StandardRetrievalStrategy` 按知识库模式选择文档类型：客服 `QUESTION/type=1`，通用 `ANSWER/type=0`；原问题与同义词补召回使用同一类型，保留文档可见范围约束。
- 新增 1 条回归用例：客服原问题和同义词请求均匹配允许文档的 QUESTION，拒绝 ANSWER 与无权限文档。修复前 4 条测试中此项失败；修复后连同现有 ZVec/RAG 测试共 38 条通过，0 失败/跳过，退出码 0，28.290 秒。
- 后端按 IDEA MCP Stop → 进程退出与端口释放 → Start 执行，PID 52383 → 56777，9999 与 Started 日志均验证。复用原有两套数据，没有重新入库、重建索引或新增业务记录。
- 确定性真实联调：2/2 通过，9.38 秒，退出码 0。[报告](.e2e/zvec-fix-baseline/summary.md)
- 在线 Agent 真实联调：2/2 通过，33.56 秒，退出码 0；gpt-6.1-sol，8 次模型调用，`--no-cache`；flaky/interrupted/skipped 均为 0。[报告](.e2e/zvec-fix-online/summary.md)
- 客服原问题现在返回切片 `2117600872695304193`，分数 `100%`，metadata.type=1；页面显示 1 条命中。通用文本仍返回原切片。[请求结果](.e2e/zvec-fix-online-evidence/1/result.json) · [页面截图](.e2e/zvec-fix-online/results/zvec-c9f4e83701c9d80f/attempt-1/screenshots/001.png)
- 两个仓库 `git diff --check` 通过；后端只改 1 个实现文件和 1 个测试文件；前端业务代码未修改。本轮同义词与权限边界由单元测试验证，未新增多身份真实联调。

复跑本次修复范围（在 `pigx-ui-vue`）：

```sh
E2E_ZVEC_TEXT_DATASET_ID=2117601296261287938 \
E2E_ZVEC_DATASET_ID=2117600872049381378 \
E2E_EVIDENCE_DIR=.e2e/zvec-fix-rerun-evidence \
pnpm --dir tests/agent-e2e test:ai --config zvec-live.config.ts \
  --grep '真实联调' --no-cache --output .e2e/zvec-fix-rerun
```

## 首次测试记录（修复前）

结论：通用文本的 ZVec 本地入库与中文召回可用，但本轮验收未通过。确认两项产品问题：客服问答召回测试始终过滤错误文档类型；Vue 新建知识库仍强制选择外部向量库，不能使用后端已支持的本地回退。

## 环境与边界

- 后端 `pigx`：`ai-dev-next`，`e91996f02`（合入 ZVec 的 PR #296）；前端 `pigx-ui-vue`：`ai-dev-next`，`691cb03777309578af0ddb6fc3c515c1e95b3645`。开始时两仓库均无未提交改动。
- macOS ARM64，Node 22.22.3；`e2e 0.21.3` / `@e2e-dev/web 0.15.3`；Chromium；在线模型 `chatgpt.responses/gpt-6.1-sol`。
- 页面 `http://127.0.0.1:8888/#/knowledge/aiDataset/index`，真实单体后端 `9999/admin`；无业务 API mock。登录使用框架 Secret 句柄，不把凭据交给 Agent。
- 前端按 `startup --frontend` 启动。旧后端 PID 75682 通过 IDEA MCP 收到 TERM 后释放端口，延迟自然退出；没有强制终止。首次 Start 遇到编译期间类缺失，待相关测试编译完成、确认无进程与监听后再次 Start；最终 PID 52383、9999 监听与 Started 日志均确认。
- 实际 embedding 模型 `Ollama:qwen3-embedding:0.6b`；解析模型沿用启用的视觉模型，但本文本/手动 QA 场景没有执行视觉解析。
- 两个测试知识库的 `storeId=null`；后端进程打开对应 `.zvec` 原生索引文件，已核对集合目录，未走现有 Milvus/SeekDB/PgVector。见 [运行证据](.e2e/zvec-runtime-evidence/runtime.json)。
- 未修改产品代码，没有构建前端生产包，没有改变原有向量库配置或删除任何已有数据。

## 覆盖与结果

| 场景 | 预期界面与请求/副作用 | 类型 | 结果 |
| --- | --- | --- | --- |
| 通用文本入库与中文召回 | 创建私有本地知识库、文本异步入库完成；页面发送 recall，显示同一切片与答案 | 真实后端、在线 Agent | 通过；1 条命中、100% 分数、正确显示三十七个月 |
| 客服问答入库与中文召回 | 手动问答向量化后，输入原问题应有命中 | 真实后端、在线 Agent | 失败；切片状态 1 且有向量 ID，但 HTTP 200/code=0/data=[]，页面结果 0 |
| 本地存储入口 | 不选外部向量库应能使用后端 null fallback | 真实页面、在线 Agent | 失败；清空向量库后触发必填校验 |
| 持久化、异常退出恢复、过滤、维度、生命周期、RAG 调用 | 现有 Java 断言与真实 native 临时目录 | 后端现有测试 | 34 通过，0 失败，0 跳过 |

API 驱动负责登录、创建独立数据、等待切片完成和接口对照；Agent 实际完成召回框填写、点击测试，以及新建入口和模式选择。清空下拉框、触发校验和断言由确定性驱动执行。在线轮次均使用 `--no-cache`，供应方 token cache 不是框架动作回放。

## 已确认问题

### P1：客服模式召回测试无命中

1. 访问测试知识库 `ZVec-1793710363142`，打开召回测试。
2. 输入“星澜设备的保修期限是多久？”，关闭重排，点击测试。
3. 文档和切片均已处理完成，向量 ID `ae5f662a-9a5b-4d68-be2b-9a409846f9c2` 存在；页面和接口仍返回 0 条。

调用链：`AiSliceServiceImpl.recall` → `StandardRetrievalStrategy.performVectorSearch` → `RagHelper.buildSearchRequest`。
`DefaultEmbeddingStrategy.java:355` 在客服 QA 写入 `type=1`，但 `StandardRetrievalStrategy.java:148` 传入空 documentType，`RagHelper.java:174` 默认取 ANSWER/type=0，最终过滤掉客服 QA。

相关实现早于本次 ZVec 合入；本轮没有对旧版本或外部向量库重跑，不能称为 ZVec 新引入的回归。影响确认限于召回测试接口，未把它扩大为聊天接口同样失败。

证据：[请求与切片状态](.e2e/zvec-online-recheck-evidence/1/result.json)、[页面截图](.e2e/zvec-online-recheck/results/zvec-c9f4e83701c9d80f/attempt-1/screenshots/001.png)。建议让召回过滤类型与知识库模式、入库类型一致。

### P2：前端无法选择本地 ZVec 回退

新建 → 通用模式 → 高级配置 → 清空向量库 → 保存，向量库下方出现“请选择向量库”。`src/views/knowledge/aiDataset/form.vue:542` 将 storeId 设为必填，下拉选项也只有现有外部向量库。

后端 `EmbeddingStoreServiceImpl.java:113` 支持无外部配置时创建 ZVec；本轮已通过真实接口创建 `storeId=null` 知识库并成功召回，证明前后端入口不一致。

复现时故意保留空名称，保证不会保存无关草稿；本项断言只检查向量库字段的错误状态。证据：[入口结果](.e2e/zvec-online-recheck-evidence/entry/result.json)、[页面截图](.e2e/zvec-online-recheck/results/zvec-de8b3bbd8acd6276/attempt-1/screenshots/001.png)。建议明确提供本地存储选项或允许留空，并解释回退行为。

## 执行记录

Java：6 个测试类共 34 条通过，耗时 32.628 秒，退出码 0。见 [测试摘要](.e2e/zvec-runtime-evidence/unit-summary.txt)。

在线首轮：1 通过、1 失败；定向在线复测：0 通过、2 失败（客服召回及新增入口）。所有轮次 flaky=0、interrupted=0、skipped=0。失败未被跳过或放宽断言掩盖。

| 轮次 | 通过 | 失败 | 跳过 | 耗时 | 退出码 |
| --- | ---: | ---: | ---: | --- | ---: |
| [zvec-baseline](.e2e/zvec-baseline/summary.md) | 0 | 1 | 0 | 4.53s | 1 |
| [zvec-baseline2](.e2e/zvec-baseline2/summary.md) | 0 | 1 | 0 | 3.34s | 1 |
| [zvec-baseline3](.e2e/zvec-baseline3/summary.md) | 0 | 1 | 0 | 3.23s | 1 |
| [zvec-baseline4](.e2e/zvec-baseline4/summary.md) | 0 | 1 | 0 | 3.37s | 1 |
| [zvec-baseline5](.e2e/zvec-baseline5/summary.md) | 0 | 1 | 0 | 3.79s | 1 |
| [zvec-baseline6](.e2e/zvec-baseline6/summary.md) | 0 | 2 | 0 | 28.12s | 1 |
| [zvec-baseline7](.e2e/zvec-baseline7/summary.md) | 1 | 1 | 0 | 18.41s | 1 |
| [zvec-online](.e2e/zvec-online/summary.md) | 1 | 1 | 0 | 36.76s | 1 |
| [zvec-entry-baseline](.e2e/zvec-entry-baseline/summary.md) | 0 | 1 | 0 | 33.02s | 1 |
| [zvec-entry-baseline2](.e2e/zvec-entry-baseline2/summary.md) | 0 | 1 | 0 | 4.33s | 1 |
| [zvec-entry-baseline3](.e2e/zvec-entry-baseline3/summary.md) | 0 | 1 | 0 | 9.57s | 1 |
| [zvec-entry-baseline4](.e2e/zvec-entry-baseline4/summary.md) | 0 | 1 | 0 | 14.75s | 1 |
| [zvec-online-recheck](.e2e/zvec-online-recheck/summary.md) | 0 | 2 | 0 | 58.71s | 1 |

调试归因：baseline/2 缺解析模型，baseline3 选到了非支持的 Parse 模型，随后改为复用页面支持的视觉模型；baseline4 未等待异步入库，补上切片状态轮询；baseline5 等待后客服仍为空，确认为产品问题；baseline6 路由缺 `/index`，修正后 baseline7 通用通过、客服失败。入口 baseline/2/3 分别修正按钮空格、框架不支持嵌套 locator、保存按钮名称，baseline4 才是有效产品复现。在线首轮客服的空结果被 Agent 判为未完成；复测明确允许空结果时停止，再由确定性断言判定失败。

真实用例关闭 trace/video，避免保留登录敏感过程；保留 runner 的 screen-at-failure、截图、脱敏业务 JSON 和报告。不得将不存在的 trace.md 当作已采集证据。

## 测试数据与未覆盖项

只创建两套私有测试数据，未清理，便于复核；可见范围仅当前用户 ID 1。无全局配置变更。

| 类型 | 知识库 ID | 文档 ID | 切片 ID |
| --- | --- | --- | --- |
| 客服问答 | 2117600872049381378 | 2117600872615612418 | 2117600872695304193 |
| 通用文本 | 2117601296261287938 | 2117601296554889217 | 2117601296873656322 |

未执行：React 管理端、多身份/跨租户真实权限、真实业务文档删除、服务重启后的业务数据恢复、聊天生成、外部向量库回归、性能压力、旧 MapDB 数据迁移。权限过滤、原生重开和异常退出恢复仅有本轮现有后端测试证据。不能据此保证全部场景无问题。

## 复跑

从 `pigx-ui-vue` 执行（复用本轮数据，不再创建记录）：

```sh
E2E_ZVEC_TEXT_DATASET_ID=2117601296261287938 \
E2E_ZVEC_DATASET_ID=2117600872049381378 \
E2E_EVIDENCE_DIR=.e2e/zvec-rerun-evidence \
pnpm --dir tests/agent-e2e test:ai --config zvec-live.config.ts \
  --no-cache --output .e2e/zvec-rerun
```

去掉两个 ID 环境变量会新建独立测试数据；确定性运行将 `test:ai` 改为 `test`。本地账号和模型沿用现有配置，默认隔离入口不会扫描本文件。

从 `pigx` 执行现有后端测试：

```sh
mvn -B -ntp -pl pigx-aigc/pigx-aigc-biz -am test \
  -DskipTests=false \
  -Dtest=ZvecEmbeddingStoreTests,ZvecStoreLifecycleTests,SimpleEmbeddingProviderZvecTests,EmbeddingStoreServiceImplTests,VectorRetrievalAugmentedGenerationStrategyTests,VectorChatRuleTests \
  -Dsurefire.failIfNoSpecifiedTests=false
```

新增文件为 `zvec-live.config.ts`、`live/zvec.e2e.ts` 和本报告。测试文件 ESLint、Prettier 检查通过；两个仓库 `git diff --check` 通过，后端无源代码修改。
