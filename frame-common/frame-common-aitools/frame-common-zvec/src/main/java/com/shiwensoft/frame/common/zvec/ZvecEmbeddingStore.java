package com.shiwensoft.frame.common.zvec;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.CosineSimilarity;
import dev.langchain4j.store.embedding.RelevanceScore;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.filter.Filter;
import lombok.Locked;
import org.zvec.binding.CollectionSchema;
import org.zvec.binding.DataType;
import org.zvec.binding.Doc;
import org.zvec.binding.FieldSchema;
import org.zvec.binding.FtsPayload;
import org.zvec.binding.IndexParams;
import org.zvec.binding.MetricType;
import org.zvec.binding.MultiQuery;
import org.zvec.binding.SubQuery;
import org.zvec.binding.VectorQuery;
import org.zvec.binding.Zvec;
import org.zvec.binding.Collection;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.*;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * 本地 Zvec 存储。每个集合独占句柄，查询可并行，写入、重建与关闭独占，避免 native handle 释放竞争。
 * 元数据按类型保存，预声明的过滤字段投影为标量列；过滤在两路召回前执行。
 */
public final class ZvecEmbeddingStore implements EmbeddingStore<TextSegment>, AutoCloseable {

	private static final ObjectMapper JSON = new ObjectMapper();

	// zvec 0.8.0 的单次原生写入上限。
	private static final int WRITE_BATCH_SIZE = 1024;

	private final ReentrantReadWriteLock lifecycleLock = new ReentrantReadWriteLock();

	private final Path path;

	private final String collectionName;

	private final FileChannel lockChannel;

	private final FileLock fileLock;

	private final Set<String> fields = new HashSet<>();

	private final ZvecMetadataFilterMapper filterMapper = new ZvecMetadataFilterMapper();

	private Collection collection;

	private Integer dimension;

	private boolean closed;

	private static final class Engine {

		static {
			Zvec.initialize(null);
		}

		static void initialize() {
		}

	}

	private ZvecEmbeddingStore(Builder builder) {
		collectionName = builder.collectionName;
		builder.metadataKeys.forEach(key -> fields.add(ZvecMetadataFilterMapper.field(key)));
		try {
			Path root = Path.of(builder.uri).toAbsolutePath().normalize();
			Files.createDirectories(root);
			root = root.toRealPath();
			// 集合名不直接作为文件路径，防止路径穿越及跨平台非法字符。
			String name = ZvecMetadataFilterMapper.field(collectionName);
			path = root.resolve(name);
			lockChannel = FileChannel.open(root.resolve(name + ".lock"), StandardOpenOption.CREATE,
					StandardOpenOption.WRITE);
			FileLock acquired;
			try {
				acquired = lockChannel.tryLock();
				if (Objects.isNull(acquired)) {
					throw new IllegalStateException("Zvec 集合已被其他进程打开: " + collectionName);
				}
			}
			catch (RuntimeException | IOException e) {
				lockChannel.close();
				throw e;
			}
			fileLock = acquired;
		}
		catch (IOException e) {
			throw new IllegalStateException("无法打开 Zvec 数据目录", e);
		}
		try {
			Engine.initialize();
			if (Files.exists(path)) {
				collection = Zvec.open(path.toString(), null);
				loadSchema();
			}
		}
		catch (RuntimeException | Error e) {
			try {
				close();
			}
			catch (RuntimeException closeFailure) {
				e.addSuppressed(closeFailure);
			}
			throw e;
		}
	}

	/**
	 * 检查集合目录是否存在，不打开原生句柄。
	 * @param uri 本地根目录
	 * @param name 逻辑集合名称
	 * @return 是否存在集合目录
	 */
	public static boolean collectionExists(String uri, String name) {
		return Files.exists(Path.of(uri).resolve(ZvecMetadataFilterMapper.field(name)));
	}

	/**
	 * 创建本地集合配置器。
	 * @return 尚未打开集合的配置器
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * 写入无文本向量并生成 ID。
	 * @param embedding 向量，不可为 null
	 * @return 生成的 ID
	 * @throws IllegalStateException 集合已关闭或维度不匹配
	 */
	@Override
	public String add(Embedding embedding) {
		String id = UUID.randomUUID().toString();
		add(id, embedding);
		return id;
	}

	/**
	 * 按 ID 写入或覆盖无文本向量。
	 * @param id 文档 ID
	 * @param embedding 向量，不可为 null
	 * @throws IllegalStateException 集合已关闭或维度不匹配
	 */
	@Override
	public void add(String id, Embedding embedding) {
		addAll(List.of(id), List.of(embedding), Collections.singletonList(null));
	}

	/**
	 * 写入向量及可选文本并生成 ID。
	 * @param embedding 向量，不可为 null
	 * @param segment 文本和元数据，可为 null
	 * @return 生成的 ID
	 * @throws IllegalStateException 集合已关闭或维度不匹配
	 */
	@Override
	public String add(Embedding embedding, TextSegment segment) {
		String id = UUID.randomUUID().toString();
		add(id, embedding, segment);
		return id;
	}

	/**
	 * 按 ID 写入或覆盖向量、文本和元数据。
	 * @param id 文档 ID
	 * @param embedding 向量，不可为 null
	 * @param segment 文本和元数据，可为 null
	 * @throws IllegalStateException 集合已关闭或维度不匹配
	 */
	public void add(String id, Embedding embedding, TextSegment segment) {
		addAll(List.of(id), List.of(embedding), Collections.singletonList(segment));
	}

	/**
	 * 分批写入无文本向量，每条生成独立 ID。
	 * @param embeddings 同维度向量列表，空列表不写入
	 * @return 与输入对应的 ID 列表
	 * @throws IllegalStateException 集合已关闭、维度不匹配或部分写入失败
	 */
	@Override
	public List<String> addAll(List<Embedding> embeddings) {
		List<String> ids = embeddings.stream().map(e -> UUID.randomUUID().toString()).toList();
		addAll(ids, embeddings, Collections.nCopies(ids.size(), null));
		return ids;
	}

	/**
	 * 每批最多写入 1024 条，依赖引擎 WAL 恢复，不逐条强制 flush。 批次间不保证事务原子性；失败前成功写入的记录保留，可按相同 ID 重试。
	 * @param ids 文档 ID 列表
	 * @param embeddings 同维度向量列表，数量必须与 ID 一致
	 * @param segments 文本列表，可为 null；非 null 时数量必须与 ID 一致
	 * @throws IllegalArgumentException 数量或批次内维度不一致
	 * @throws IllegalStateException 集合已关闭、维度不匹配或部分写入失败
	 */
	@Override
	@Locked.Write("lifecycleLock")
	public void addAll(List<String> ids, List<Embedding> embeddings, List<TextSegment> segments) {
		checkOpen();
		if (ids.size() != embeddings.size() || (Objects.nonNull(segments) && segments.size() != ids.size())) {
			throw new IllegalArgumentException("ids、embeddings、segments 数量必须一致");
		}
		if (embeddings.isEmpty()) {
			return;
		}
		int required = embeddings.get(0).dimension();
		for (Embedding embedding : embeddings) {
			if (embedding.dimension() != required) {
				throw new IllegalArgumentException("批次内向量维度不一致");
			}
		}
		ensureCollection(required);
		for (int start = 0; start < ids.size(); start += WRITE_BATCH_SIZE) {
			int end = Math.min(start + WRITE_BATCH_SIZE, ids.size());
			List<Doc> docs = new ArrayList<>(end - start);
			try {
				for (int i = start; i < end; i++) {
					Doc doc = new Doc();
					docs.add(doc);
					doc.setPK(ids.get(i));
					doc.addVectorFP32Field("vector", embeddings.get(i).vector());
					TextSegment segment = Objects.isNull(segments) ? null : segments.get(i);
					doc.addStringField("text", Objects.isNull(segment) ? "" : segment.text());
					Map<String, Object> metadata = Objects.isNull(segment) ? Map.of() : segment.metadata().toMap();
					doc.addStringField("metadata", encodeMetadata(metadata));
					for (Map.Entry<String, Object> entry : metadata.entrySet()) {
						addMetadata(doc, entry.getKey(), entry.getValue());
					}
				}
				Collection.WriteResult result = collection.upsert(docs);
				if (result.errorCount != 0 || result.successCount != end - start) {
					throw new IllegalStateException("Zvec 批量写入部分失败: " + result);
				}
			}
			finally {
				Doc.freeDocs(docs);
			}
		}
	}

	/**
	 * 检索权限过滤后的向量；有文本时用引擎 RRF 融合排序。 返回分数和 minScore 均为归一化 cosine，融合排名分不作为相似度。
	 * @param request 查询向量必填，文本和过滤条件可选
	 * @return 最多 maxResults 条满足 minScore 的结果；未创建集合返回空结果
	 * @throws IllegalStateException 集合已关闭或维度不匹配
	 * @throws IllegalArgumentException 过滤条件不受支持
	 */
	@Override
	@Locked.Read("lifecycleLock")
	public EmbeddingSearchResult<TextSegment> search(EmbeddingSearchRequest request) {
		checkOpen();
		Embedding query = Objects.requireNonNull(request.queryEmbedding(), "queryEmbedding 不能为空");
		validateDimension(query.dimension());
		String filter = filterMapper.map(request.filter(), fields);
		if (Objects.isNull(collection)) {
			return new EmbeddingSearchResult<>(List.of());
		}
		return new EmbeddingSearchResult<>(query(request, filter).stream()
			.filter(match -> match.score() >= request.minScore())
			.limit(request.maxResults())
			.toList());
	}

	private List<EmbeddingMatch<TextSegment>> query(EmbeddingSearchRequest request, String filter) {
		List<Doc> docs;
		if (Objects.nonNull(request.query()) && !request.query().isBlank()) {
			try (MultiQuery query = new MultiQuery();
					SubQuery vector = new SubQuery();
					SubQuery text = new SubQuery();
					FtsPayload payload = new FtsPayload()) {
				vector.setFieldName("vector");
				vector.setQueryVector(request.queryEmbedding().vector());
				vector.setNumCandidates(request.maxResults());
				text.setFieldName("text");
				text.setNumCandidates(request.maxResults());
				payload.setMatchString(request.query());
				text.setFts(payload);
				query.addSubQuery(vector);
				query.addSubQuery(text);
				// 保留两路候选的并集，在相似度过滤后才截取最终 topK。
				query.setTopk(Math.multiplyExact(request.maxResults(), 2));
				query.setRerankRrf(60);
				query.setIncludeVector(false);
				query.setOutputFields(new String[0]);
				if (Objects.nonNull(filter)) {
					query.setFilter(filter);
				}
				docs = collection.query(query);
			}
			// FTS 不能直接投影向量，按 ID 回读后恢复引擎的融合顺序。
			List<String> ids;
			try {
				ids = docs.stream().map(Doc::getPK).toList();
			}
			finally {
				Doc.freeDocs(docs);
			}
			if (ids.isEmpty()) {
				return List.of();
			}
			docs = collection.fetch(ids);
			Map<String, Integer> ranks = new HashMap<>();
			for (int i = 0; i < ids.size(); i++) {
				ranks.put(ids.get(i), i);
			}
			docs.sort(Comparator.comparingInt(doc -> ranks.get(doc.getPK())));
		}
		else {
			try (VectorQuery query = new VectorQuery()) {
				query.setFieldName("vector");
				query.setQueryVector(request.queryEmbedding().vector());
				query.setTopK(request.maxResults());
				query.setIncludeVector(true);
				if (Objects.nonNull(filter)) {
					query.setFilter(filter);
				}
				docs = collection.query(query);
			}
		}
		try {
			return docs.stream().map(doc -> {
				Embedding embedding = Embedding.from(doc.getVectorFP32Field("vector"));
				double score = RelevanceScore
					.fromCosineSimilarity(CosineSimilarity.between(request.queryEmbedding(), embedding));
				return new EmbeddingMatch<>(score, doc.getPK(), embedding, doc.getStringField("text").isEmpty() ? null
						: TextSegment.from(doc.getStringField("text"), decodeMetadata(doc.getStringField("metadata"))));
			}).toList();
		}
		finally {
			Doc.freeDocs(docs);
		}
	}

	/**
	 * 幂等删除指定 ID 的记录。
	 * @param id 文档 ID
	 * @throws IllegalStateException 集合已关闭或删除失败
	 */
	@Override
	public void remove(String id) {
		removeAll(List.of(id));
	}

	/**
	 * 幂等删除给定 ID，忽略不存在的记录。
	 * @param ids 要删除的 ID，空集合不执行删除
	 * @throws IllegalStateException 集合已关闭或部分删除失败
	 */
	@Override
	@Locked.Write("lifecycleLock")
	public void removeAll(java.util.Collection<String> ids) {
		checkOpen();
		if (Objects.nonNull(collection) && !ids.isEmpty()) {
			// SDK 将不存在的 ID 计为错误，先查出实际存在的记录，保持删除幂等。
			List<Doc> docs = collection.fetch(ids.stream().distinct().toList());
			List<String> existing;
			try {
				existing = docs.stream().map(Doc::getPK).toList();
			}
			finally {
				Doc.freeDocs(docs);
			}
			if (existing.isEmpty()) {
				return;
			}
			Collection.WriteResult result = collection.delete(existing);
			if (result.errorCount != 0 || result.successCount != existing.size()) {
				throw new IllegalStateException("Zvec 批量删除部分失败: " + result);
			}
		}
	}

	/**
	 * 按预声明元数据字段删除记录，保留 schema。
	 * @param filter 删除条件；null 表示删除全部记录
	 * @throws IllegalStateException 集合已关闭
	 * @throws IllegalArgumentException 过滤条件不受支持
	 */
	@Override
	@Locked.Write("lifecycleLock")
	public void removeAll(Filter filter) {
		checkOpen();
		String expression = filterMapper.map(filter, fields);
		if (Objects.nonNull(collection)) {
			collection.deleteByFilter(Objects.isNull(expression) ? "metadata IS NOT NULL" : expression);
		}
	}

	/**
	 * 删除全部记录，保留维度及 schema。
	 * @throws IllegalStateException 集合已关闭
	 */
	@Override
	public void removeAll() {
		removeAll((Filter) null);
	}

	/**
	 * 显式物理删除集合，保留目录锁；当前实例可按新维度重新写入。
	 * @throws IllegalStateException 集合已关闭
	 */
	@Locked.Write("lifecycleLock")
	public void deleteCollection() {
		checkOpen();
		if (Objects.nonNull(collection)) {
			collection.destroy();
			collection = null;
		}
		dimension = null;
	}

	/**
	 * 等待正在执行的操作结束后释放原生句柄和目录锁，保留磁盘数据。 重复调用无副作用；关闭后的操作会被拒绝。
	 * @throws IllegalStateException 目录锁释放失败
	 */
	@Override
	@Locked.Write("lifecycleLock")
	public void close() {
		if (closed) {
			return;
		}
		try {
			if (Objects.nonNull(collection)) {
				collection.close();
				collection = null;
			}
		}
		finally {
			closed = true;
			try (lockChannel) {
				fileLock.release();
			}
			catch (IOException e) {
				throw new IllegalStateException("释放 Zvec 目录锁失败", e);
			}
		}
	}

	private void checkOpen() {
		if (closed) {
			throw new IllegalStateException("Zvec store 已关闭: " + collectionName);
		}
	}

	private void validateDimension(int required) {
		if (Objects.nonNull(dimension) && dimension != required) {
			throw new IllegalStateException(
					"Zvec 集合维度不匹配，请显式重建: " + collectionName + "，已有=" + dimension + "，请求=" + required);
		}
	}

	private void ensureCollection(int required) {
		validateDimension(required);
		if (Objects.nonNull(collection)) {
			return;
		}
		try (CollectionSchema schema = new CollectionSchema("embeddings");
				FieldSchema vector = new FieldSchema("vector", DataType.VECTOR_FP32, false, required);
				IndexParams hnsw = IndexParams.createHNSW(MetricType.COSINE, 16, 200);
				FieldSchema text = new FieldSchema("text", DataType.STRING, false, 0);
				IndexParams fts = IndexParams.createFTS("jieba", new String[] { "lowercase" }, null);
				FieldSchema metadata = new FieldSchema("metadata", DataType.STRING, false, 0)) {
			vector.setIndexParams(hnsw);
			text.setIndexParams(fts);
			schema.addField(vector);
			schema.addField(text);
			schema.addField(metadata);
			for (String name : fields) {
				try (FieldSchema scalar = new FieldSchema(name, DataType.STRING, true, 0);
						IndexParams invert = IndexParams.createInvert(true, false)) {
					scalar.setIndexParams(invert);
					schema.addField(scalar);
				}
			}
			collection = Zvec.createAndOpen(path.toString(), schema, null);
			dimension = required;
		}
	}

	private void loadSchema() {
		try (CollectionSchema schema = collection.getSchema(); FieldSchema vector = schema.getField("vector")) {
			dimension = vector.getDimension();
			for (String name : fields) {
				if (!schema.hasField(name)) {
					throw new IllegalStateException("Zvec 过滤字段配置与已有 schema 不一致，请显式重建");
				}
			}
		}
	}

	private void addMetadata(Doc doc, String key, Object value) {
		String field = ZvecMetadataFilterMapper.field(key);
		if (fields.contains(field)) {
			doc.addStringField(field, java.util.HexFormat.of()
				.formatHex(ZvecMetadataFilterMapper.value(value).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
		}
	}

	private static String encodeMetadata(Map<String, Object> metadata) {
		Map<String, List<String>> typed = new LinkedHashMap<>();
		metadata.forEach((key, value) -> typed.put(key, List.of(value.getClass().getSimpleName(), value.toString())));
		try {
			return JSON.writeValueAsString(typed);
		}
		catch (JsonProcessingException e) {
			throw new IllegalArgumentException("metadata 编码失败", e);
		}
	}

	private static Metadata decodeMetadata(String json) {
		try {
			Map<String, List<String>> typed = JSON.readValue(json, new TypeReference<>() {
			});
			Map<String, Object> values = new LinkedHashMap<>();
			typed.forEach((key, pair) -> values.put(key, switch (pair.get(0)) {
				case "String" -> pair.get(1);
				case "UUID" -> UUID.fromString(pair.get(1));
				case "Integer" -> Integer.valueOf(pair.get(1));
				case "Long" -> Long.valueOf(pair.get(1));
				case "Float" -> Float.valueOf(pair.get(1));
				case "Double" -> Double.valueOf(pair.get(1));
				default -> throw new IllegalArgumentException("未知 metadata 类型: " + pair.get(0));
			}));
			return Metadata.from(values);
		}
		catch (JsonProcessingException e) {
			throw new IllegalStateException("metadata 解码失败", e);
		}
	}

	/** 配置本地独占集合；build 时获取目录锁，首次写入时创建 schema。 */
	public static final class Builder {

		private String uri = ".zvec";

		private String collectionName;

		private Set<String> metadataKeys = Set.of();

		/**
		 * 本地存储目录。
		 * @param uri 根目录，不可为空
		 * @return 当前配置器
		 */
		public Builder uri(String uri) {
			this.uri = uri;
			return this;
		}

		/**
		 * 指定逻辑集合名，实际路径经安全映射。
		 * @param collectionName 集合名称，不可为空
		 * @return 当前配置器
		 */
		public Builder collectionName(String collectionName) {
			this.collectionName = collectionName;
			return this;
		}

		/**
		 * 预声明可过滤字段；未声明元数据仍可保存。
		 * @param keys 字段名集合，不可为 null
		 * @return 当前配置器
		 */
		public Builder metadataKeys(Set<String> keys) {
			this.metadataKeys = Set.copyOf(keys);
			return this;
		}

		/**
		 * 获取集合目录锁并打开已有集合，首次写入前不创建数据文件。
		 * @return 独占集合实例，调用方负责关闭
		 * @throws IllegalArgumentException 目录或集合名为空
		 * @throws IllegalStateException 目录不可用、集合已被打开或 schema 不匹配
		 */
		public ZvecEmbeddingStore build() {
			if (Objects.isNull(uri) || uri.isBlank() || Objects.isNull(collectionName) || collectionName.isBlank()) {
				throw new IllegalArgumentException("uri 和 collectionName 不能为空");
			}
			return new ZvecEmbeddingStore(this);
		}

	}

}
