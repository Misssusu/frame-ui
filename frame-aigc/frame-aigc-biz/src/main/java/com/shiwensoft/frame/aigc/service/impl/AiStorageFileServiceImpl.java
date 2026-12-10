package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.img.ImgUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.EmbedBizTypeEnums;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiEmbedStoreEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.entity.AiStorageFileEntity;
import com.shiwensoft.frame.aigc.mapper.AiEmbedStoreMapper;
import com.shiwensoft.frame.aigc.mapper.AiStorageFileMapper;
import com.shiwensoft.frame.aigc.service.AiAssistantArkService;
import com.shiwensoft.frame.aigc.service.AiDashscopeAssistantService;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.service.AiStorageFileService;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.filter.Filter;
import feign.Response;
import lombok.Cleanup;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.aigc.service.impl.EmbeddingStoreServiceImpl.EMBEDDING_STORE_MAP;
import static dev.langchain4j.store.embedding.filter.MetadataFilterBuilder.metadataKey;

/**
 * AI存储文件表
 *
 * @author frame
 * @date 2025-09-30 13:56:22
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiStorageFileServiceImpl extends ServiceImpl<AiStorageFileMapper, AiStorageFileEntity>
		implements AiStorageFileService {

	private static final String ARK_PROVIDER = "Ark";

	private static final String ALIYUN_PROVIDER = "Aliyun";

	/**
	 * AI存储文件配置键
	 */
	public static final String AI_STORAGE_FILE = "AI_STORAGE_FILE_COLLECTION";

	/**
	 * 嵌入存储服务
	 */
	private final EmbeddingStoreService embeddingStoreService;

	/**
	 * AI助手ARK服务
	 */
	private final ModelProvider modelProvider;

	/**
	 * 远程文件服务
	 */
	private final RemoteFileService remoteFileService;

	/**
	 * 知识库配置属性
	 */
	private final AiKnowledgeProperties knowledgeProperties;

	/**
	 * 向量库配置Mapper
	 */
	private final AiEmbedStoreMapper aiEmbedStoreMapper;

	/**
	 * DashScope助手服务
	 */
	private final AiDashscopeAssistantService aiDashscopeAssistantService;

	/**
	 * AI模型配置服务
	 */
	private final AiModelService aiModelService;

	@Async
	@Override
	@SneakyThrows
	public void embedFile(Long fileId, Long tenantId) {
		TenantBroker.runAs(tenantId, t -> {
			// 查询文件信息
			AiStorageFileEntity storageFileEntity = baseMapper.selectById(fileId);

			// 下载文件内容
			@Cleanup
			Response response = remoteFileService.getFile(storageFileEntity.getFileUrl());
			@Cleanup
			InputStream inputStream = response.body().asInputStream();

			// 将图片转为base64编码
            BufferedImage bufferedImage = ImageIO.read(inputStream);
            if (Objects.isNull(bufferedImage)) {
                log.error("文件内容无法解析为图片，fileId={}", fileId);
                throw new CheckedException("文件不是有效的图片格式");
            }
            String encodeToString = ImgUtil.toBase64DataUri(bufferedImage, ImgUtil.IMAGE_TYPE_PNG);

			// 获取可用的多模态向量模型
			AiModelEntity modelEntity = getAvailableMultimodalModel();

			// 根据模型类型进行向量化
			List<Float> embeddingFloat = embedImageWithMultimodalModel(encodeToString, modelEntity);

			// 保存向量化结果
			saveEmbeddingResult(fileId, storageFileEntity, embeddingFloat, modelEntity);
		});
	}

	/**
	 * 获取可用的多模态向量模型
	 * <p>
	 * @return 可用的多模态向量模型配置
	 * @throws IllegalStateException 如果没有找到任何可用的模型
	 */
	private AiModelEntity getAvailableMultimodalModel() {
		AiModelEntity modelEntity = aiModelService.getDefaultMultimodalEmbeddingModel();
		if (Objects.isNull(modelEntity)) {
			log.error("未找到可用的默认多模态向量模型配置");
			throw new IllegalStateException("未找到可用的多模态向量模型配置，请先配置支持多模态的向量模型");
		}

		return modelEntity;
	}

	/**
	 * 判断是否为ARK模型
	 * @param modelEntity 模型配置
	 * @return true表示是ARK模型
	 */
	private boolean isArkModel(AiModelEntity modelEntity) {
		return Objects.nonNull(modelEntity) && StrUtil.equalsIgnoreCase(modelEntity.getProvider(), ARK_PROVIDER);
	}

	private boolean isAliyunModel(AiModelEntity modelEntity) {
		return Objects.nonNull(modelEntity) && StrUtil.equalsIgnoreCase(modelEntity.getProvider(), ALIYUN_PROVIDER);
	}

	private CheckedException unsupportedMultimodalProvider(AiModelEntity modelEntity) {
		String provider = Objects.nonNull(modelEntity) ? modelEntity.getProvider() : StrUtil.EMPTY;
		String modelName = Objects.nonNull(modelEntity) ? modelEntity.getModelName() : StrUtil.EMPTY;
		return new CheckedException("暂不支持该多模态向量模型厂商: " + provider + StrUtil.COLON + modelName);
	}

	static String buildAiStorageCollectionName(AiModelEntity aiModelEntity) {
		return AI_STORAGE_FILE + StrUtil.UNDERLINE + aiModelEntity.getDimensions();
	}

	private List<Float> embedImageWithMultimodalModel(String imageBase64, AiModelEntity modelEntity) {
		if (isArkModel(modelEntity)) {
			return embedFileWithArk(imageBase64, modelEntity);
		}
		if (isAliyunModel(modelEntity)) {
			return embedFileWithDashScope(imageBase64, modelEntity);
		}
		throw unsupportedMultimodalProvider(modelEntity);
	}

	private List<Float> embedTextWithMultimodalModel(String text, AiModelEntity modelEntity) {
		if (isArkModel(modelEntity)) {
			return embedTextWithArk(text, modelEntity);
		}
		if (isAliyunModel(modelEntity)) {
			return embedTextWithDashScope(text, modelEntity);
		}
		throw unsupportedMultimodalProvider(modelEntity);
	}

	/**
	 * 执行向量搜索并返回文件列表
	 * @param queryEmbedding 查询向量
	 * @param embeddingStore 向量存储
	 * @return 匹配的文件列表
	 */
	private List<AiStorageFileEntity> executeVectorSearch(Embedding queryEmbedding,
			EmbeddingStore<TextSegment> embeddingStore) {
		// 构建向量搜索请求
		Filter typeFilter = metadataKey(EmbedBizTypeEnums.Fields.type)
			.isEqualTo(EmbedBizTypeEnums.STORAGE_FILE.getType());

		EmbeddingSearchRequest searchRequest = EmbeddingSearchRequest.builder()
			.queryEmbedding(queryEmbedding)
			.maxResults(knowledgeProperties.getInMemorySearch().getTopK())
			.minScore(knowledgeProperties.getInMemorySearch().getMinScore())
			.filter(typeFilter)
			.build();

		// 在向量库中搜索相似文件
		EmbeddingSearchResult<TextSegment> searchResult = embeddingStore.search(searchRequest);
		List<EmbeddingMatch<TextSegment>> matches = searchResult.matches();

		// 提取文件ID并查询文件信息
		List<Long> fileIds = matches.stream().map(match -> {
			TextSegment segment = match.embedded();
			if (segment != null && segment.metadata() != null) {
                Object fileId = segment.metadata().toMap().get(AiStorageFileEntity.Fields.fileId);
				if (fileId != null) {
					return Long.parseLong(fileId.toString());
				}
			}
			return null;
		}).filter(Objects::nonNull).collect(Collectors.toList());

		if (fileIds.isEmpty()) {
			return new ArrayList<>();
		}

        // 批量查询文件信息，并按入参 fileIds 的顺序（向量相似度）返回
        Map<Long, AiStorageFileEntity> fileMap = listByIds(fileIds).stream()
                .collect(Collectors.toMap(AiStorageFileEntity::getFileId, file -> file));
        return fileIds.stream().map(fileMap::get).filter(Objects::nonNull).collect(Collectors.toList());
	}

	/**
	 * 使用ARK模型进行图片向量化
	 * @param imageBase64 图片Base64编码
	 * @param arkModelEntity ARK模型配置
	 * @return 向量化结果
	 */
	private List<Float> embedFileWithArk(String imageBase64, AiModelEntity arkModelEntity) {
		AiAssistantArkService arkAssistant = modelProvider.getArkAssistant(arkModelEntity.getName());
        return arkAssistant.embedImage(arkModelEntity, imageBase64);
	}

	/**
	 * 使用DashScope模型进行图片向量化
	 * <p>
	 * 支持阿里云所有多模态向量模型
	 * @param imageBase64 图片Base64编码
	 * @return 向量化结果
	 */
	@SneakyThrows
	private List<Float> embedFileWithDashScope(String imageBase64, AiModelEntity aiModelEntity) {
		List<Double> doubleEmbedding = aiDashscopeAssistantService.multimodal(aiModelEntity, imageBase64,
				ModelTypeEnums.IMAGE.getType());

		// 转换Double到Float
		return doubleEmbedding.stream().map(Double::floatValue).collect(Collectors.toList());
	}

	/**
	 * 使用ARK模型进行文本向量化
	 * @param text 文本内容
	 * @param arkModelEntity ARK模型配置
	 * @return 向量化结果
	 */
	private List<Float> embedTextWithArk(String text, AiModelEntity arkModelEntity) {
		AiAssistantArkService arkAssistant = modelProvider.getArkAssistant(arkModelEntity.getName());
        return arkAssistant.embedText(arkModelEntity, text);
	}

	/**
	 * 使用DashScope模型进行文本向量化
	 * <p>
	 * 使用阿里云多模态向量模型处理文本内容
	 * @param text 文本内容
	 * @param dashscopeModelEntity DashScope模型配置
	 * @return 向量化结果
	 */
	@SneakyThrows
	private List<Float> embedTextWithDashScope(String text, AiModelEntity dashscopeModelEntity) {
		// 阿里云多模态模型支持文本向量化,但建议图像/音频/视频使用多模态,文本使用专用嵌入模型
		log.debug("使用阿里云多模态模型 {} 进行文本向量化", dashscopeModelEntity.getModelName());

		// 将文本转换为向量 - 使用multimodal方法处理文本类型
		List<Double> doubleEmbedding = aiDashscopeAssistantService.multimodal(dashscopeModelEntity, text,
				ModelTypeEnums.CHAT.getType());

		// 转换Double到Float
		return doubleEmbedding.stream().map(Double::floatValue).collect(Collectors.toList());
	}

	/**
	 * 保存向量化结果到向量库
	 * @param fileId 文件ID
	 * @param storageFileEntity 文件实体
	 * @param embeddingFloat 向量化结果
	 * @param usedModelEntity 使用的模型配置
	 */
	private void saveEmbeddingResult(Long fileId, AiStorageFileEntity storageFileEntity, List<Float> embeddingFloat,
			AiModelEntity usedModelEntity) {
		EmbeddingStore<TextSegment> embeddingStore = validateAndCreateEmbeddingStore(fileId, usedModelEntity);
		TextSegment textSegment = TextSegment.textSegment(storageFileEntity.getFileName(),
				Metadata.from(Map.of(EmbedBizTypeEnums.Fields.type, EmbedBizTypeEnums.STORAGE_FILE.getType(),
                        AiStorageFileEntity.Fields.fileId, fileId)));

		Embedding embedding = Embedding.from(embeddingFloat);
		String embedId = embeddingStore.add(embedding, textSegment);
		storageFileEntity.setExtInfo(embedId);

		// 更新文件的向量化状态
		storageFileEntity.setAiAnalyzed(YesNoEnum.YES.getCode());
		baseMapper.updateById(storageFileEntity);
	}

	/**
	 * 验证并创建嵌入式存储
	 * @param fileId 文件ID
	 * @param aiModelEntity
	 * @return 嵌入式存储
	 */
	private EmbeddingStore<TextSegment> validateAndCreateEmbeddingStore(Long fileId, AiModelEntity aiModelEntity) {
		// 判断模型配置是否为空
		if (Objects.isNull(aiModelEntity)) {
			throw new IllegalStateException("未找到多模态向量模型配置，请先配置模型");
		}

		if (Objects.isNull(aiModelEntity.getDimensions()) || aiModelEntity.getDimensions() <= 0) {
			throw new IllegalStateException("多模态向量模型未配置向量维度: " + aiModelEntity.getModelName());
		}

		String collectionName = buildAiStorageCollectionName(aiModelEntity);
		EmbeddingStore<TextSegment> embeddingStore = EMBEDDING_STORE_MAP.get(collectionName);

		if (Objects.nonNull(embeddingStore)) {
			return embeddingStore;
		}

		// 获取第一个默认的向量库配置
		AiEmbedStoreEntity embedStoreEntity = aiEmbedStoreMapper.selectOne(
				Wrappers.<AiEmbedStoreEntity>lambdaQuery().orderByAsc(AiEmbedStoreEntity::getStoreId).last("LIMIT 1"));

		// 判断向量库配置是否为空
		if (Objects.isNull(embedStoreEntity)) {
			log.error("未找到默认的向量库配置，无法进行文件向量化处理，文件ID: {}", fileId);
			throw new IllegalStateException("未找到默认的向量库配置，请先配置向量库");
		}

		return embeddingStoreService.embeddingStore(collectionName, embedStoreEntity, aiModelEntity);
	}

	/**
	 * 根据关键词搜索相似文件
	 * <p>
	 * 使用默认多模态向量模型执行文本向量化。
	 * @param keyword 搜索关键词
	 * @return 相似文件列表，关键词为空时返回空列表
	 */
	@Override
	@SneakyThrows
	public List<AiStorageFileEntity> searchByVector(String keyword) {
		if (StrUtil.isBlank(keyword)) {
			return new ArrayList<>();
		}

		// 获取可用的多模态向量模型
		AiModelEntity modelEntity = getAvailableMultimodalModel();

		// 根据模型类型进行文本向量化
		List<Float> embeddingFloat = embedTextWithMultimodalModel(keyword, modelEntity);

		// 执行向量搜索
		EmbeddingStore<TextSegment> embeddingStore = validateAndCreateEmbeddingStore(null, modelEntity);
		Embedding queryEmbedding = Embedding.from(embeddingFloat);
		return executeVectorSearch(queryEmbedding, embeddingStore);
	}

	/**
	 * 根据图片搜索相似文件
	 * <p>
	 * 使用默认多模态向量模型执行图片向量化。
	 * @param imageBase64 图片Base64编码
	 * @return 相似文件列表，图片为空时返回空列表
	 */
	@Override
	@SneakyThrows
	public List<AiStorageFileEntity> searchByImage(String imageBase64) {
		if (StrUtil.isBlank(imageBase64)) {
			return new ArrayList<>();
		}

		// 获取可用的多模态向量模型
		AiModelEntity modelEntity = getAvailableMultimodalModel();

		// 根据模型类型进行图片向量化
		List<Float> embeddingFloat = embedImageWithMultimodalModel(imageBase64, modelEntity);

		// 执行向量搜索
		EmbeddingStore<TextSegment> embeddingStore = validateAndCreateEmbeddingStore(null, modelEntity);
		Embedding queryEmbedding = Embedding.from(embeddingFloat);
		return executeVectorSearch(queryEmbedding, embeddingStore);
	}

}
