# Zvec 本地向量存储

本模块实现 LangChain4j `EmbeddingStore<TextSegment>`。
使用 `org.zvec:zvec-java:0.8.0` 和 JavaCPP/JNI，不需要独立向量数据库服务。
该 Java 发布包捆绑的上游核心基线是 `v0.8.0-beta2`；升级时同时核对绑定和核心版本。

## AIGC 配置

```yaml
pig:
  ai:
    zvec:
      uri: /data/pigx/zvec
```

`uri` 是目录，默认 `.zvec`。部署时给该目录配置持久化卷，
由单个 AIGC 进程使用；多个服务副本共享向量数据仍使用 Milvus、Qdrant 等外部存储。
适配层通过文件锁防止同一集合被重复打开，不应删除运行中目录下的 `.lock` 文件。

首次使用：

1. 设置数据目录及写权限，启动服务。内置语义路由由初始化流程建立。
2. 新建知识库，导入文档并生成向量。
3. 对代表性问题核对召回、中文关键词、文档权限和 `minScore`。

普通检索异常不会自动删除数据。模型维度不匹配时返回错误，需显式清理集合并重建。
`deleteCollection()` 会物理删除当前集合；`removeAll()` 只删除记录，保留维度和 schema。
关闭服务只释放句柄，不删除数据。现有外部向量库路由保持不变。

## 适配契约

- UUID 或显式字符串 ID，批量 upsert 每批最多 1024 条并检查错误数；批次间不保证事务原子性。
  写入、删除依赖引擎 WAL，不逐条强制 flush；进程异常退出恢复由独立 JVM 测试验证，未模拟掉电。
- metadata 保留 String、UUID、Integer、Long、Float、Double 类型。
- 所有查询的返回分数和 `minScore` 均使用 LangChain4j 的归一化 cosine：`(cosine + 1) / 2`。
- 带 query 文本时，通过 Zvec `MultiQuery` 执行向量和 Jieba 全文检索，由引擎 RRF 排序。
  两路各取 topK，保留至多 2 × topK 个候选；回读向量后按 cosine 过滤 `minScore`，再截取 topK。
  排名分不作为相似度返回；仅关键词命中但相似度不足的内容不会通过匹配率阈值。
- 新建全文索引使用 `lowercase` token filter，英文关键词不区分大小写。
- Zvec 的全文查询不能直接返回向量，适配器按混合召回 ID 批量回读，保留 RRF 排序。
- 支持 `IsEqualTo`、`IsIn`、`And`。过滤同时下推到向量和全文召回，不在 topK 后补做权限过滤。
  字符串与数值不混淆；相同数值的 Integer/Long 等按数值比较；未知字段匹配为空。
- Zvec 当前不支持动态新增字符串列，因此调用 builder 时通过 `metadataKeys(Set<String>)`
  预声明可过滤字段。其余 metadata 仍完整保存，但不参与过滤。修改过滤字段配置需要显式重建集合。
  AIGC 知识库预声明 datasetId、documentId、type、sliceId、groupId、sourceType、recordId；
  内置语义路由预声明 type、tempId。元数据键使用安全字段名映射，值使用带类型前缀的十六进制编码。
- 同集合查询使用读锁并行执行，写入、删除、重建和关闭使用写锁，防止释放正在使用的原生句柄。
  原生文档按写入批次释放；高频并发或大数据规模仍需按部署环境做基准测试。
- 删除知识库在数据库事务提交后清理本地专属集合；缓存失效关闭本地句柄但保留磁盘数据。
  外部向量库保留原有删除策略。向量模型配置变更提交后触发现有异步语义路由初始化，
  初始化期间不保证路由索引完整可用。
- 集合维度由首次写入确定。知识库向量模型维度发生变化时，应新建知识库并重新处理文档。
  `deleteCollection()` 是受调用方控制的显式底层操作。

## 验证

```bash
mvn -B -ntp -pl pigx-aigc/pigx-aigc-biz -am test \
  -DskipTests=false \
  -Dtest=ZvecEmbeddingStoreTests,ZvecStoreLifecycleTests,SimpleEmbeddingProviderZvecTests,EmbeddingStoreServiceImplTests,VectorRetrievalAugmentedGenerationStrategyTests,VectorChatRuleTests \
  -Dsurefire.failIfNoSpecifiedTests=false
```

测试使用临时目录与真实原生库，覆盖重开、跨 JVM 非正常关闭后的恢复、中文混合检索、权限过滤、
metadata 类型、混合检索相似度阈值、显式维度重建、句柄关闭竞争和 Simple 搜索失败不删库。
`ZvecProcessProbe` 是测试用独立进程入口，用于 Linux 容器中的写入与恢复核验。

本轮在 macOS ARM64 / Java 17 执行模块及 AIGC 定向测试，包括不显式 flush 的独立进程恢复。
本轮未运行完整服务端到端测试或 Linux 容器验收，不构成生产性能与掉电恢复保证。
