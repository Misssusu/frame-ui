package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.github.yulichang.toolkit.SpringContentUtils;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.*;
import com.shiwensoft.frame.aigc.dto.AiCrawleDocumentDTO;
import com.shiwensoft.frame.aigc.dto.AiDocumentDTO;
import com.shiwensoft.frame.aigc.dto.JinaReadAndFetchContentResponse;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.service.AiDocumentRoleService;
import com.shiwensoft.frame.aigc.service.AiDocumentService;
import com.shiwensoft.frame.aigc.service.AiJinaReaderAssistantService;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.service.AiNoMemoryStreamAssistantService;
import com.shiwensoft.frame.aigc.service.AiSliceService;
import com.shiwensoft.frame.aigc.support.handler.rag.Neo4jEmbeddingStoreFactory;
import com.shiwensoft.frame.aigc.support.handler.webfetch.DeepSeekWebFetchClient;
import com.shiwensoft.frame.aigc.support.liteflow.document.DocumentProcessService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.provider.SimpleEmbeddingProvider;
import com.shiwensoft.frame.aigc.support.provider.TagClassifierProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import dev.langchain4j.classification.TextClassifier;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.parser.TextDocumentParser;
import dev.langchain4j.data.document.parser.apache.poi.ApachePoiDocumentParser;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.model.openai.OpenAiChatModelName;
import dev.langchain4j.model.openai.OpenAiTokenCountEstimator;
import feign.Response;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.neo4j.driver.*;
import org.neo4j.driver.Record;
import org.neo4j.driver.types.Node;
import org.neo4j.driver.types.Relationship;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpHeaders;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.KNOWLEDGE_RAG_SUMMARY;
import static com.shiwensoft.frame.aigc.support.provider.SimpleEmbeddingProvider.TEMP_ID;

/**
 * AI知识文档服务实现类
 * <p>
 * 管理知识库中的文档资源 支持文档上传、解析、切片和向量化 提供网页抓取和文档总结功能
 *
 * @author pig
 * @date 2024-03-14 13:38:59
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AiDocumentServiceImpl extends ServiceImpl<AiDocumentMapper, AiDocumentEntity>
		implements AiDocumentService {

	/**
	 * Jina Reader服务 用于网页内容抓取
	 */
	private final AiJinaReaderAssistantService readerAssistantService;

	/**
	 * 文档处理服务（LiteFlow）
	 */
	@Lazy
	private final DocumentProcessService documentProcessService;

	/**
	 * AI知识库配置属性
	 */
	private final AiKnowledgeProperties knowledgeProperties;

	/**
	 * 数据集数据访问层
	 */
	private final AiDatasetMapper datasetMapper;

	/**
	 * 文档切片服务
	 */
	private final AiSliceService sliceService;

	/**
	 * 模型提供者
	 */
	private final ModelProvider modelProvider;

	private final AiModelService modelService;

	/**
	 * 远程文件服务
	 */
	private final RemoteFileService remoteFileService;

	/**
	 * 标签分类器提供者
	 */
	private final TagClassifierProvider classifierProvider;

	/**
	 * 文档可见角色服务
	 */
	private final AiDocumentRoleService documentRoleService;

	/**
	 * 分页查询文档列表
	 * <p>
	 * 支持按条件筛选文档
	 * @param page 分页参数
	 * @param aiDocument 查询条件
	 * @return 文档分页数据
	 */
	@Override
	public Page<AiDocumentEntity> getDocumentPage(Page<AiDocumentEntity> page, AiDocumentEntity aiDocument) {
		return baseMapper.getDocumentPage(page, aiDocument);
	}

	/**
	 * 查询文档详情，可按需回填可见角色ID。
	 * @param id 文档ID
	 * @param includeRoleIds 是否回填可见角色ID
	 * @return 文档详情
	 */
	@Override
	public AiDocumentEntity getDocumentById(Long id, boolean includeRoleIds) {
		AiDocumentEntity document = baseMapper.selectById(id);
		if (document != null && includeRoleIds) {
			document.setRoleIds(documentRoleService.listRoleIds(id));
			document.setVisibleUsers(documentRoleService.listVisibleUsers(id));
		}
		return document;
	}

	/**
	 * 更新文档及其可见主体配置；visibleUsers 非 null 时优先于旧 roleIds，空列表解除限制。
	 * @param aiDocument 文档更新内容
	 * @return 是否更新成功
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public boolean updateDocument(AiDocumentEntity aiDocument) {
		boolean updated = baseMapper.updateById(aiDocument) > 0;
		if (updated && Objects.nonNull(aiDocument.getVisibleUsers())) {
			documentRoleService.replaceVisibleUsers(aiDocument.getId(), aiDocument.getVisibleUsers());
		}
		else if (updated && Objects.nonNull(aiDocument.getRoleIds())) {
			documentRoleService.replaceRoleIds(aiDocument.getId(), aiDocument.getRoleIds());
		}
		return updated;
	}

	/**
	 * 异步保存文档（已废弃，使用 DocumentProcessService）
	 * <p>
	 * 使用 LiteFlow 文档处理服务处理文档
	 * @param aiDocumentDTO 文档信息
	 * @deprecated 使用 {@link DocumentProcessService} 替代
	 */
	@Override
	@Deprecated
	public void save(AiDocumentDTO aiDocumentDTO) {
		Long tenantId = TenantContextHolder.getTenantId();
		String sourceType = aiDocumentDTO.getSourceType();
		if (SourceTypeEnums.UPLOAD.getType().equals(sourceType)) {
			documentProcessService.processUpload(aiDocumentDTO, tenantId);
		}
		else if (SourceTypeEnums.TEXT.getType().equals(sourceType)
				|| SourceTypeEnums.URL.getType().equals(sourceType)) {
			documentProcessService.processText(aiDocumentDTO, tenantId);
		}
		else if (SourceTypeEnums.QA.getType().equals(sourceType)) {
			documentProcessService.processExcelQa(aiDocumentDTO, tenantId);
		}
		else if (SourceTypeEnums.MANUAL_QA.getType().equals(sourceType)) {
			documentProcessService.processManualQa(aiDocumentDTO, tenantId);
		}
	}

	/**
	 * 批量删除文档及其切片
	 * <p>
	 * 级联删除文档对应的所有切片和向量数据 使用事务确保数据一致性
	 * @param idList 文档ID列表
	 * @return 删除成功返回true
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public Boolean removeDocumentAndSliceBatchByIds(List<Long> idList) {
		for (Long documentId : idList) {
			sliceService.removeSliceAndEmbeddingByDocumentId(documentId);
		}

		documentRoleService.removeByDocumentIds(idList);
		// 删除文档记录
		baseMapper.deleteBatchIds(idList);
		return Boolean.TRUE;
	}

	/**
	 * 重试失败的文档处理
	 * <p>
	 * 使用 LiteFlow 智能重试流程
	 * @param documentId 文档ID
	 */
	@Override
	public void retryDocument(Long documentId) {
		Long tenantId = TenantContextHolder.getTenantId();
		documentProcessService.retryDocument(documentId, tenantId);
	}

	/**
	 * 生成文档总结
	 * <p>
	 * 使用AI模型对文档内容进行总结 仅处理开启了预总结功能的知识库文档 QA类型文档不需要总结
	 * @param documentEntity 待总结的文档
	 */
	@Override
	public void summaryDocument(AiDocumentEntity documentEntity) {
		AiDatasetEntity aiDataset = datasetMapper.selectById(documentEntity.getDatasetId());

		// 检查是否开启文档总结功能
		if (YesNoEnum.NO.getCode().equals(aiDataset.getPreSummary())) {
			return;
		}

		// QA类型文档不需要总结
		if (SourceTypeEnums.QA.getType().equals(documentEntity.getSourceType())) {
			return;
		}

		// 查询文档的所有切片
		List<AiSliceEntity> sliceEntityList = sliceService
			.list(Wrappers.<AiSliceEntity>lambdaQuery().eq(AiSliceEntity::getDocumentId, documentEntity.getId()));

		if (sliceEntityList.isEmpty()) {
			return;
		}

		AiNoMemoryStreamAssistantService memoryStreamAssistantService = modelProvider
			.getAiNoMemoryStreamAssistant(aiDataset.getSummaryModel())
			.getValue();

		// 合并所有切片内容
		String documentContent = sliceEntityList.stream()
			.map(AiSliceEntity::getContent)
			.collect(Collectors.joining(StrUtil.LF));

		try {
			Mono<String> resultFlux = memoryStreamAssistantService
				.chat(PromptBuilder.render(KNOWLEDGE_RAG_SUMMARY,
						Map.of(AiDocumentEntity.Fields.summary,
								StrUtil.subSufByLength(documentContent, knowledgeProperties.getMaxSummary()))))
				.reduce(StrUtil.EMPTY, (acc, value) -> acc + value);

			// 处理R1模型的思维链标记
			String replacedAll = Objects.requireNonNull(resultFlux.block())
				.replaceAll("<think>[\\s\\S]*?</think>", StrUtil.EMPTY);
			documentEntity.setSummary(documentEntity.getName() + replacedAll);
			documentEntity.setSummaryStatus(SummaryStatusEnums.SUMMARYED.getStatus());
		}
		catch (Exception e) {
			log.warn("文档 {} 总结失败", documentEntity.getName(), e);
			documentEntity.setSummaryFailReason(e.getMessage());
			documentEntity.setSummaryStatus(SummaryStatusEnums.FAILED.getStatus());
		}

		baseMapper.updateById(documentEntity);
	}

	/**
	 * 为文档实体打标签 (异步打标签)
	 * @param documentEntity 需要打标签的文档实体
	 * @param tenantId 租户ID
	 */
	@Async
	@Override
	public void tagsDocument(AiDocumentEntity documentEntity, Long tenantId) {
		TenantBroker.runAs(tenantId, t -> {
			// 文档有设置标签，跳过 AI 自动打标签
			if (!ArrayUtil.isEmpty(documentEntity.getTags())) {
				return;
			}

			// 知识库没有设置标签，跳过 AI 自动打标签
			AiDatasetEntity aiDatasetEntity = datasetMapper.selectById(documentEntity.getDatasetId());
			if (ArrayUtil.isEmpty(aiDatasetEntity.getTags())) {
				return;
			}

			// 查询文档的所有切片
			List<AiSliceEntity> sliceEntityList = sliceService
				.list(Wrappers.<AiSliceEntity>lambdaQuery().eq(AiSliceEntity::getDocumentId, documentEntity.getId()));

			if (sliceEntityList.isEmpty()) {
				return;
			}

			// 合并所有切片内容
			String documentContent = sliceEntityList.stream()
				.map(AiSliceEntity::getContent)
				.collect(Collectors.joining(StrUtil.LF));
			TextClassifier<String> classify = classifierProvider.getClassify(documentEntity.getDatasetId().toString(),
					CollUtil.toList(aiDatasetEntity.getTags()));
			// 向量分类
			List<String> classified = classify.classify(StrUtil.subPre(documentContent,
					knowledgeProperties.getInMemorySearch().getMaxSegmentSizeInChars()));
			if (CollUtil.isEmpty(classified)) {
				return;
			}

			// 更新自动分类结果
			documentEntity.setTags(classified.toArray(String[]::new));
			baseMapper.updateById(documentEntity);
		});
	}

	/**
	 * 文档向量化处理
	 * <p>
	 * 将文档内容切片并向量化存储 用于内存向量库的快速检索 支持多种文档格式的解析
	 * @param name 文件名称
	 * @return 处理结果
	 * @throws IOException 文件读取异常
	 */
	@Override
	public R embedDocument(String name) throws IOException {
		// 从远程服务获取文件
		Response response = remoteFileService.getFile(name);
		InputStream inputStream = response.body().asInputStream();
		// 根据文件类型选择解析器
		String extName = FileUtil.extName(name);
		Document textDocument = FileTypeEnums.TXT.getType().equalsIgnoreCase(extName)
				? new TextDocumentParser().parse(inputStream) : new ApachePoiDocumentParser().parse(inputStream);
		// 创建文档切片器
		DocumentSplitter documentSplitter = DocumentSplitters.recursive(
				knowledgeProperties.getInMemorySearch().getMaxSegmentSizeInChars(),
				knowledgeProperties.getInMemorySearch().getMaxOverlapSizeInChars(),
				new OpenAiTokenCountEstimator(OpenAiChatModelName.GPT_6_1_TERRA));

		// 对每个切片进行向量化存储
		documentSplitter.split(textDocument).forEach(segment -> {
			segment.metadata().put(TEMP_ID, SecureUtil.md5(name));
			segment.metadata().put(EmbedBizTypeEnums.Fields.type, EmbedBizTypeEnums.CHAT2FILE.getType());
			SimpleEmbeddingProvider.add(segment);
		});
		return R.ok();
	}

	/**
	 * 爬取网页文档内容
	 * <p>
	 * 按已启用的解析模型选择 DeepSeek Fetch 或 Jina Reader，默认模型优先。
	 * @param crawleDocumentDTO 包含URL和抓取配置的请求参数
	 * @return 抓取到的文档内容
	 * @throws IllegalArgumentException 参数无效
	 * @throws IllegalStateException 服务未配置或抓取失败
	 */
	@Override
	public String crawleDocument(AiCrawleDocumentDTO crawleDocumentDTO) {
		// listEnabledModels 已按默认标记、创建时间倒序排列
		String fetchModel = modelService.listEnabledModels(new String[] { ModelTypeEnums.PARSE.getType() })
			.stream()
			.map(AiModelEntity::getModelName)
			.filter(name -> StrUtil.equalsAny(name, ModelSupportEnums.DEEPSEEK_FETCH.getCode(),
					ModelSupportEnums.JINA_READER.getCode()))
			.findFirst()
			.orElseThrow(() -> new IllegalStateException("请先在解析模型中启用 DeepSeek Fetch 或 Jina Reader"));
		if (ModelSupportEnums.DEEPSEEK_FETCH.getCode().equals(fetchModel)) {
			if (StrUtil.isNotBlank(crawleDocumentDTO.getSettings())) {
				throw new IllegalArgumentException("DeepSeek Fetch 不支持指定网页元素");
			}
			// 直接读取当前租户配置，Fetch 的启用状态不依赖 Search 模型。
			AiModelEntity model = modelService.getByModelName(ModelSupportEnums.DEEPSEEK_FETCH.getCode());
			if (Objects.isNull(model) || !YesNoEnum.YES.getCode().equals(model.getEnabled())
					|| !ModelSupportEnums.DEEPSEEK_FETCH.getProvider().equals(model.getProvider())) {
				throw new IllegalStateException("请在 DeepSeek 厂商下配置并启用 deepseek-web-fetch 解析模型");
			}
			if (StrUtil.isBlank(model.getApiKey())) {
				throw new IllegalStateException("请先配置 DeepSeek 厂商的 API Key");
			}
			// 整次请求在管理端默认的 50 秒超时之前结束。
			return new DeepSeekWebFetchClient(model.getBaseUrl(), model.getApiKey(), Duration.ofSeconds(40))
				.fetch(crawleDocumentDTO.getUrl());
		}
		AiModelEntity aiModelEntity = modelProvider.getByModelName(ModelSupportEnums.JINA_READER.getCode());

		if (aiModelEntity == null) {
			throw new IllegalStateException("请先配置并启用 Jina Reader 模型");
		}

		// 调用 Jina Reader Assistant API 获取内容
		Map<String, String> headers = new HashMap<>(4);
		headers.put(HttpHeaders.AUTHORIZATION,
				StrUtil.format("{} {}", OAuth2AccessToken.TokenType.BEARER.getValue(), aiModelEntity.getApiKey()));
		headers.put("X-Retain-Images", "none");
		headers.put("X-Proxy", "auto");

		if (StrUtil.isNotBlank(crawleDocumentDTO.getSettings())) {
			headers.put("X-Target-Selector", crawleDocumentDTO.getSettings());
		}

		try {
			JinaReadAndFetchContentResponse res = readerAssistantService.readAndFetchContent(crawleDocumentDTO.getUrl(),
					headers);
			if (Objects.isNull(res) || Objects.isNull(res.getData()) || StrUtil.isBlank(res.getData().getContent())) {
				throw new IllegalStateException("Jina 未返回可用正文");
			}
			return StrUtil.nullToEmpty(res.getData().getTitle()) + StrUtil.nullToEmpty(res.getData().getDescription())
					+ res.getData().getContent();
		}
		catch (Exception e) {
			log.warn("Jina 网页抓取失败，异常类型：{}", e.getClass().getSimpleName());
			throw new IllegalStateException("Jina 网页抓取失败，请检查服务配置或稍后重试", e);
		}
	}

	/**
	 * 根据数据集ID和节点ID获取图节点数据
	 * @param datasetId 数据集ID
	 * @param nodeId 节点ID
	 * @return 图节点数据
	 */
	@Override
	public R getGraphNodeData(Long datasetId, Long nodeId) {
		// 1. 获取数据集信息（假设有这个方法）
		AiDatasetEntity datasetEntity = datasetMapper.selectById(datasetId);

		// 2. 获取Neo4j驱动（修复重复初始化问题）
		Driver driver = SpringContentUtils.getBean(Neo4jEmbeddingStoreFactory.class)
			.getDriver(datasetEntity.getCollectionName());

		try (Session session = driver.session()) {
			// 3. 查询节点信息
			String cypher = "MATCH (n) WHERE id(n) = $nodeId RETURN n";

			Result result = session.run(cypher, Values.parameters("nodeId", nodeId));

			if (result.hasNext()) {
				Record record = result.next();
				Node node = record.get("n").asNode();

				// 4. 构建返回数据
				Map<String, Object> nodeData = new HashMap<>();
				nodeData.put("id", node.id());
				nodeData.put("labels", node.labels());

				Map resultMap = new HashMap(node.asMap());
				resultMap.remove("embedding"); // 移除embedding字段
				nodeData.put("properties", resultMap);

				return R.ok(nodeData);
			}
			else {
				return R.failed("节点不存在");
			}

		}
		catch (Exception e) {
			log.error("查询节点失败: datasetId={}, nodeId={}", datasetId, nodeId, e);
			return R.failed("查询节点失败: " + e.getMessage());
		}
	}

	/**
	 * 获取图表数据
	 * @param documentId 文档ID
	 * @return 图表数据
	 */
	@Override
	public R getGraphData(Long documentId) {
		// 查询文档和对应知识库的配置信息
		AiDocumentEntity aiDocumentEntity = baseMapper.selectById(documentId);
		AiDatasetEntity datasetEntity = datasetMapper.selectById(aiDocumentEntity.getDatasetId());

		Driver driver = SpringContentUtils.getBean(Neo4jEmbeddingStoreFactory.class)
			.getDriver(datasetEntity.getCollectionName());

		// 查询图谱数据并转换为D3.js格式
		Map<String, Object> graph = new HashMap<>();
		List<Map<String, Object>> nodes = new ArrayList<>();
		List<Map<String, Object>> relationships = new ArrayList<>();
		Set<String> nodeIds = new HashSet<>();

		try (Session session = driver.session()) {
			// 查询节点和关系
			String query = """
					MATCH (n)-[r]->(m)
					WHERE n.documentId = $documentId
					RETURN n, r, m
					LIMIT $limit
					""";
			Result result = session.run(query,
					Map.of("documentId", documentId.toString(), "limit", knowledgeProperties.getGraphLimit()));

			while (result.hasNext()) {
				org.neo4j.driver.Record record = result.next();

				// 处理源节点
				Node sourceNode = record.get("n").asNode();
				String sourceId = String.valueOf(sourceNode.id());
				if (!nodeIds.contains(sourceId)) {
					nodes.add(createNodeMap(sourceNode, sourceId));
					nodeIds.add(sourceId);
				}

				// 处理目标节点
				Node targetNode = record.get("m").asNode();
				String targetId = String.valueOf(targetNode.id());
				if (!nodeIds.contains(targetId)) {
					nodes.add(createNodeMap(targetNode, targetId));
					nodeIds.add(targetId);
				}

				// 处理关系
				Relationship relationship = record.get("r").asRelationship();
				relationships.add(createRelationshipMap(relationship, sourceId, targetId));
			}

			// 如果没有关系，只查询节点
			if (nodes.isEmpty()) {
				Result nodeResult = session.run("""
						MATCH (n)
						WHERE n.documentId = $documentId
						RETURN n
						LIMIT $limit
						""", Map.of("documentId", documentId.toString(), "limit", knowledgeProperties.getGraphLimit()));
				while (nodeResult.hasNext()) {
					Record record = nodeResult.next();
					Node node = record.get("n").asNode();
					String nodeId = String.valueOf(node.id());
					if (!nodeIds.contains(nodeId)) {
						nodes.add(createNodeMap(node, nodeId));
						nodeIds.add(nodeId);
					}
				}
			}
		}

		graph.put("nodes", nodes);
		graph.put("links", relationships);
		return R.ok(graph);
	}

	/**
	 * 创建节点映射
	 */
	private Map<String, Object> createNodeMap(Node node, String nodeId) {
		Map<String, Object> nodeMap = new HashMap<>();
		nodeMap.put("id", nodeId);
		nodeMap.put("label", getNodeLabel(node));
		nodeMap.put("group", getNodeGroup(node));

		// 处理节点属性，移除或清空embedding字段
		Map<String, Object> properties = new HashMap<>(node.asMap());
		properties.remove("embedding"); // 移除embedding字段
		properties.remove("text"); // 移除text字段
		nodeMap.put("properties", properties);
		return nodeMap;
	}

	/**
	 * 创建关系映射
	 */
	private Map<String, Object> createRelationshipMap(Relationship relationship, String sourceId, String targetId) {
		Map<String, Object> linkMap = new HashMap<>();
		linkMap.put("source", sourceId);
		linkMap.put("target", targetId);
		linkMap.put("type", relationship.type());
		linkMap.put("id", String.valueOf(relationship.id()));

		// 关系属性
		Map<String, Object> properties = new HashMap<>(relationship.asMap());
		linkMap.put("properties", properties);

		return linkMap;
	}

	/**
	 * 获取节点标签
	 */
	private String getNodeLabel(Node node) {
		// 尝试从常见的属性中获取标签
		Map<String, Object> props = node.asMap();
		if (props.containsKey("name")) {
			return props.get("name").toString();
		}
		if (props.containsKey("title")) {
			return props.get("title").toString();
		}
		if (props.containsKey("label")) {
			return props.get("label").toString();
		}

		// 如果没有合适的属性，使用节点类型
		Iterator<String> labels = node.labels().iterator();
		if (labels.hasNext()) {
			return labels.next();
		}

		return "Node " + node.id();
	}

	/**
	 * 获取节点分组（用于D3.js着色）
	 */
	private String getNodeGroup(Node node) {
		Iterator<String> labels = node.labels().iterator();
		if (labels.hasNext()) {
			return labels.next();
		}
		return "default";
	}

}
