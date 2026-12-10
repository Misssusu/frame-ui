# Vue 工作流画布回归 · 2026-11-23

四条新增画布用例均通过固定步骤和在线 Agent 两种检查。八条用例的固定步骤全部通过。测试在 Chromium 中访问本地 Vue 管理端（8888），业务接口由 fixture 拦截。断言检查实际页面及前端发出的请求，未调用真实业务模型或写入真实流程。

| 检查 | 结果 | 记录 |
| --- | --- | --- |
| 全部固定步骤 | 8/8，17.24 秒 | [运行摘要](.e2e/canvas-1123-complete-baseline/summary.md) |
| 在线主轮 | 6/7，177.90 秒，其中来源有效性用例按设计使用固定步骤 | [运行摘要](.e2e/canvas-1123-online/summary.md) |
| 在线上下文菜单与发布校验 | 1/1，17.76 秒 | [运行摘要](.e2e/canvas-1123-context-online/summary.md) |

## 覆盖范围

- 从搜索结果添加节点，检查节点位置避开已有节点，再撤销和重做。
- 修改节点名称、插入输入变量后直接试运行。执行请求包含当前画布和输入值，保存请求次数为零。
- 从“文本问答”创建流程，检查创建请求有三个节点、两条连接，并进入可试运行的新画布。
- 从输入端口添加节点时检查结束节点限制。发布无效流程时，点击错误提示可以打开对应节点。
- 回归变量未绑定时的草稿、试运行和发布规则，变量来源、循环作用域，以及消息模板和图片提示词的变量绑定。

模板消息编辑用例首次在线运行时，Agent 在替换编辑器内容的步骤用完八次操作，该轮未完成保存重开的验收。固定步骤通过，随后使用相同用例和原操作指令单独复跑，在线 Agent 完成了编辑、保存及重开检查。该用例两次在线结果不同。[单独复跑](.e2e/canvas-1123-template-repeat/summary.md) · [首次失败轨迹](.e2e/canvas-1123-online/results/ai-flow-template-inputs-c2412d823577b9f8/trace.md)

编写新用例期间修正过开关的点击位置和当前断言库不支持的数组匹配方法。表中固定步骤结果取修正后整组重跑。此次未逐一拖动所有类型的节点，也未连接外部业务服务执行各节点。

## 复跑

在本目录执行。在线运行将 test 换为 test:ai，并指定另一输出目录。使用 e2e 0.23.1、@e2e-dev/web 0.16.0，在线 Agent 模型为 gpt-6.2-sol。

```sh
pnpm test specs/ai-flow-canvas-review.e2e.ts specs/ai-flow-required-source.e2e.ts specs/ai-flow-template-inputs.e2e.ts --workers 2 --no-cache --output .e2e/canvas-vue-repeat
```
