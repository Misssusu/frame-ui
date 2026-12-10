package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.aigc.constant.KnowledgeModeEnums;
import com.shiwensoft.frame.aigc.constant.SliceStatusEnums;
import com.shiwensoft.frame.aigc.constant.SourceTypeEnums;
import com.shiwensoft.frame.aigc.dto.*;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.mapper.AiSliceMapper;
import com.shiwensoft.frame.aigc.service.AiDocumentRoleService;
import com.shiwensoft.frame.aigc.service.AiSliceService;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.EmbeddingStrategy;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.RagHelper;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.StrategyFactory;
import com.shiwensoft.frame.aigc.support.handler.rag.strategy.impl.StandardRetrievalStrategy;
import com.shiwensoft.frame.aigc.support.handler.source.ManualQaSourceTypeHandler;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.JSONRepairUtil;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.shiwensoft.frame.common.data.tenant.TenantBroker;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.SIMILAR_QUESTIONS_MANUAL_USER;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.SIMILAR_QUESTIONS_SYSTEM;

/**
 * AI知识切片服务实现类
 * <p>
 * 管理知识库文档的切片和向量化 支持向量检索、全文检索和重排序 提供切片的增删改查和命中统计功能
 *
 * @author pig
 * @date 2024-03-14 13:39:40
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiSliceServiceImpl extends ServiceImpl<AiSliceMapper, AiSliceEntity> implements AiSliceService {

    /**
     * 嵌入向量存储服务 用于存储和检索切片的向量数据
     */
    private final EmbeddingStoreService embeddingStoreService;

    /**
     * 文档数据访问层 用于查询和更新文档信息
     */
    private final AiDocumentMapper documentMapper;

    /**
     * 文档可见角色服务 用于清理文档角色关系
     */
    private final AiDocumentRoleService documentRoleService;

    /**
     * 数据集数据访问层 用于获取知识库配置信息
     */
    private final AiDatasetMapper aiDatasetMapper;

    /**
     * 策略工厂 用于获取合适的向量化和检索策略
     */
    @Lazy
    private final StrategyFactory strategyFactory;

    /**
     * 手动问答文档处理器
     */
    private final ManualQaSourceTypeHandler manualQaSourceTypeHandler;

    /**
     * 模型提供者 用于获取AI模型实例
     */
    private final ModelProvider modelProvider;

    /**
     * 批量删除切片及对应的嵌入向量
     * <p>
     * 删除数据库中的切片记录，并按文档分组从向量库删除对应向量。知识库记录缺失时只删切片、跳过向量库。
     *
     * @param sliceIdList 切片ID列表
     * @return 删除成功返回true
     */
    @Override
    public Boolean removeSliceAndEmbeddingById(List<Long> sliceIdList) {
        List<AiSliceEntity> aiSliceEntityList = baseMapper.selectByIds(sliceIdList);

        baseMapper.deleteByIds(sliceIdList);

        // 分组 List<documentId,List<id>>
        Map<Long, List<AiSliceEntity>> listMap = aiSliceEntityList.stream().collect(Collectors.groupingBy(AiSliceEntity::getDocumentId));

        listMap.forEach((documentId, sliceList) -> {
            AiDocumentEntity documentEntity = documentMapper.selectById(documentId);
            List<String> qdrantIdList = sliceList.stream().map(AiSliceEntity::getQdrantId).filter(Objects::nonNull).toList();

            try {
                AiDatasetEntity aiDatasetEntity = aiDatasetMapper.selectById(documentEntity.getDatasetId());
                if (aiDatasetEntity == null) {
                    log.warn("知识库不存在，跳过删除向量: documentId={}, datasetId={}", documentId,
                            documentEntity.getDatasetId());
                    return;
                }
                embeddingStoreService.delete(aiDatasetEntity.getCollectionName(), qdrantIdList);
            } catch (Exception e) {
                log.error("删除向量失败", e);
            }
        });

        return Boolean.TRUE;
    }

    /**
     * 更新切片内容
     * <p>
     * 更新切片的文本内容 将切片状态重置为未向量化 自动触发重新向量化处理
     *
     * @param aiSlice 待更新的切片实体
     * @return 更新成功返回true
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean updateSlice(AiSliceEntity aiSlice) {
        // 更新数据的数据 (状态设置为未向量化)
        aiSlice.setSliceStatus(SliceStatusEnums.UNSLICED.getStatus());
        this.updateById(aiSlice);
        // 更新向量 (状态为未向量化)
        AiDocumentEntity aiDocumentEntity = documentMapper.selectById(aiSlice.getDocumentId());
        this.embedSlice(aiDocumentEntity, SliceStatusEnums.UNSLICED);
        return Boolean.TRUE;
    }

    /**
     * 知识召回接口
     * <p>
     * 使用策略模式支持向量检索、全文检索和重排序 根据用户查询内容从知识库中检索相关切片 返回相关度最高的知识片段供AI回答使用
     *
     * @param requestDTO 召回请求参数，包含查询内容、TopK等配置
     * @return 召回的切片列表，包含内容、分数和元数据
     */
    @Override
    public List<AiSliceReCallDTO> recall(AiSliceReCallRequestDTO requestDTO) {
        // 查询知识库配置
        AiDatasetEntity dataset = aiDatasetMapper.selectById(requestDTO.getDatasetId());
        if (Objects.isNull(dataset)) {
            log.warn("知识库不存在: {}", requestDTO.getDatasetId());
            return List.of();
        }

        // 获取向量存储实例
        EmbeddingStore<TextSegment> embeddingStore = embeddingStoreService.embeddingStore(dataset.getCollectionName());
        StandardRetrievalStrategy standardRetrievalStrategy = SpringUtil.getBean(StandardRetrievalStrategy.class);
        return standardRetrievalStrategy.performRetrieval(requestDTO, dataset, embeddingStore);
    }

    /**
     * 根据文档ID删除切片和向量
     * <p>
     * 删除指定文档的所有切片 同时清理向量数据库中的对应数据 常用于文档删除或重新解析场景
     *
     * @param id 文档ID
     */
    @Override
    public void removeSliceAndEmbeddingByDocumentId(Long id) {
        List<AiSliceEntity> sliceEntityList = baseMapper.selectList(Wrappers.<AiSliceEntity>lambdaQuery().eq(AiSliceEntity::getDocumentId, id));
        List<Long> idList = sliceEntityList.stream().map(AiSliceEntity::getSliceId).toList();

        if (CollUtil.isNotEmpty(idList)) {
            this.removeSliceAndEmbeddingById(idList);
        }
    }

    /**
     * 异步更新切片和文档的命中次数
     * <p>
     * 统计知识召回的使用情况 用于分析热门知识和优化检索策略 同时更新切片和对应文档的命中计数
     *
     * @param qdrantIdList 向量数据库中的ID列表
     * @param tenantId 租户ID
     */
    @Override
    @Async
    public void updateHitCount(List<String> qdrantIdList, Long tenantId) {
        TenantBroker.runAs(tenantId, t -> {
            baseMapper.selectList(Wrappers.<AiSliceEntity>lambdaQuery().in(AiSliceEntity::getQdrantId, qdrantIdList)).forEach(slice -> {
                baseMapper.update(Wrappers.<AiSliceEntity>lambdaUpdate().setSql("hit_count = hit_count + 1").eq(AiSliceEntity::getSliceId, slice.getSliceId()));

                documentMapper.update(Wrappers.<AiDocumentEntity>lambdaUpdate().setSql("hit_count = hit_count + 1").eq(AiDocumentEntity::getId, slice.getDocumentId()));
            });
        });
    }

    /**
     * 将文档切片进行向量化处理
     * <p>
     * 使用策略模式处理不同类型向量存储的向量化逻辑 支持带摘要的向量化，提高检索效果 处理失败的切片会标记为失败状态等待重试
     *
     * @param documentEntity   文档实体对象
     * @param sliceStatusEnums 要处理的切片状态
     */
    @Override
    public void embedSlice(AiDocumentEntity documentEntity, SliceStatusEnums sliceStatusEnums) {
        // 查询指定文档下指定状态的所有切片
        List<AiSliceEntity> aiSliceEntityList = this.list(Wrappers.<AiSliceEntity>lambdaQuery().eq(AiSliceEntity::getDocumentId, documentEntity.getId()).eq(AiSliceEntity::getSliceStatus, sliceStatusEnums.getStatus()));

        // 获取知识库配置，用于向量化参数
        AiDatasetEntity aiDataset = aiDatasetMapper.selectById(documentEntity.getDatasetId());

        if (Objects.isNull(aiDataset)) {
            // 知识库不存在，删除孤立文档
            log.warn("知识库不存在，删除孤立文档: {}", documentEntity.getId());
            if (documentMapper.deleteById(documentEntity.getId()) > 0) {
                documentRoleService.removeByDocumentIds(List.of(documentEntity.getId()));
            }
            return;
        }

        // 检查是否需要跳过摘要处理
        if (RagHelper.shouldSkipSummary(aiDataset, documentEntity)) {
            log.debug("跳过摘要处理: {}", documentEntity.getName());
            return;
        }

        // 获取向量存储实例
        EmbeddingStore<TextSegment> embeddingStore = embeddingStoreService.embeddingStore(aiDataset.getCollectionName());

        // 获取合适的向量化策略并执行处理
        EmbeddingStrategy embeddingStrategy = strategyFactory.getEmbeddingStrategy(embeddingStore);

        log.debug("使用向量化策略: {} 处理文档: {}", embeddingStrategy.getClass().getSimpleName(), documentEntity.getName());

        try {
            embeddingStrategy.processEmbedding(documentEntity, aiDataset, aiSliceEntityList, embeddingStore);

            // 更新文档状态
            documentMapper.updateById(documentEntity);

            log.debug("文档向量化完成: {}, 处理切片数: {}", documentEntity.getName(), aiSliceEntityList.size());

        } catch (Exception e) {
            log.error("文档向量化失败: {}", documentEntity.getName(), e);
        }
    }

    /**
     * 手动录入问答对（客服模式专用）
     * <p>
     * 创建虚拟文档并生成问答切片，支持主问题、相似问法和答案附图
     * 切片创建后自动触发向量化处理
     *
     * @param dto 手动问答数据
     * @return 是否成功
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean saveManualQa(ManualQaDTO dto) {
        // 验证知识库存在且为客服模式
        AiDatasetEntity dataset = aiDatasetMapper.selectById(dto.getDatasetId());
        if (Objects.isNull(dataset)) {
            log.warn("知识库不存在: {}", dto.getDatasetId());
            return Boolean.FALSE;
        }

        if (!KnowledgeModeEnums.isServiceMode(dataset.getKnowledgeMode())) {
            log.warn("当前知识库非客服模式，不支持手动问答: {}", dto.getDatasetId());
            return Boolean.FALSE;
        }

        // 构建文档DTO
        AiDocumentDTO documentDTO = new AiDocumentDTO();
        documentDTO.setDatasetId(dto.getDatasetId());
        documentDTO.setSourceType(SourceTypeEnums.MANUAL_QA.getType());
        documentDTO.setFileStatus("1"); // 已处理
        documentDTO.setManualQa(dto);

        // 使用ManualQaSourceTypeHandler处理
        AiDocumentEntity documentEntity = manualQaSourceTypeHandler.saveDocument(documentDTO);
        manualQaSourceTypeHandler.saveSlice(documentEntity, documentDTO);

        // 触发向量化处理
        this.embedSlice(documentEntity, SliceStatusEnums.UNSLICED);

        log.info("手动问答录入成功: datasetId={}, question={}", dto.getDatasetId(), dto.getQuestion());
        return Boolean.TRUE;
    }

    /**
     * AI生成相似问法
     * <p>
     * 使用AI模型根据原问题和答案生成语义相似但表达不同的问法
     * 用于扩充问答库，提高召回率
     *
     * @param datasetId 知识库ID
     * @param question  原问题
     * @param answer    原答案（可选）
     * @param count     生成数量
     * @return 生成的相似问法列表
     */
    @Override
    public List<String> generateSimilarQuestions(Long datasetId, String question, String answer, Integer count) {
        // 验证知识库存在
        AiDatasetEntity dataset = aiDatasetMapper.selectById(datasetId);
        if (Objects.isNull(dataset)) {
            log.warn("知识库不存在: {}", datasetId);
            return List.of();
        }

        try {
            // 获取AI模型
            ChatModel chatModel = modelProvider.getAiAssistant(dataset.getSummaryModel()).getKey();

            // 构建提示词
            String systemPrompt = PromptBuilder.render(SIMILAR_QUESTIONS_SYSTEM);

            String prompt = PromptBuilder.render(SIMILAR_QUESTIONS_MANUAL_USER, Map.of("question", question, "answer", StrUtil.blankToDefault(answer, "暂无参考答案")));

            // 调用AI生成
            ChatResponse response = chatModel.chat(SystemMessage.from(systemPrompt), UserMessage.from(prompt));

            String repairedJson = JSONRepairUtil.repair(response.aiMessage().text());
            // 解析JSON（期望格式：["问题1", "问题2", ...]）
            JSONArray questions = JSONUtil.parseArray(repairedJson);
            return questions.toList(String.class);

        } catch (Exception e) {
            log.error("生成相似问法失败: question={}", question, e);
            return List.of();
        }
    }

    /**
     * 获取手动问答详情
     * <p>
     * 根据文档ID查询所有切片，第一条为主问题，其余为相似问法
     *
     * @param documentId 文档ID
     * @return 问答详情
     */
    @Override
    public ManualQaDetailDTO getManualQaDetail(Long documentId) {
        // 查询文档信息
        AiDocumentEntity document = documentMapper.selectById(documentId);
        if (Objects.isNull(document)) {
            log.warn("文档不存在: {}", documentId);
            return null;
        }

        // 查询该文档下的所有切片
        List<AiSliceEntity> sliceList = this.list(Wrappers.<AiSliceEntity>lambdaQuery()
                .eq(AiSliceEntity::getDocumentId, documentId)
                .orderByAsc(AiSliceEntity::getSliceId));

        if (CollUtil.isEmpty(sliceList)) {
            log.warn("文档无切片数据: {}", documentId);
            return null;
        }

        ManualQaDetailDTO detail = new ManualQaDetailDTO();
        detail.setDocumentId(documentId);
        detail.setDatasetId(document.getDatasetId());

        // 第一条为主问题
        AiSliceEntity primarySlice = sliceList.get(0);
        detail.setQuestion(primarySlice.getContent());
        detail.setAnswer(primarySlice.getAnswerText());

        // 解析图片JSON
        if (ArrayUtil.isNotEmpty(primarySlice.getImages())) {
            detail.setImages(CollUtil.toList(primarySlice.getImages()));
        }

        // 其余为相似问法
        List<String> similarQuestions = sliceList.stream()
                .skip(1)
                .map(AiSliceEntity::getContent)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.toList());
        detail.setSimilarQuestions(similarQuestions);

        return detail;
    }

    /**
     * 更新手动问答
     * <p>
     * 1. 删除原有切片和向量
     * 2. 重新创建切片
     * 3. 触发向量化
     *
     * @param dto 更新参数
     * @return 是否成功
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean updateManualQa(ManualQaUpdateDTO dto) {
        // 查询文档信息
        AiDocumentEntity document = documentMapper.selectById(dto.getDocumentId());
        if (Objects.isNull(document)) {
            log.warn("文档不存在: {}", dto.getDocumentId());
            return Boolean.FALSE;
        }

        // 验证知识库存在且为客服模式
        AiDatasetEntity dataset = aiDatasetMapper.selectById(document.getDatasetId());
        if (Objects.isNull(dataset)) {
            log.warn("知识库不存在: {}", document.getDatasetId());
            return Boolean.FALSE;
        }

        if (!KnowledgeModeEnums.isServiceMode(dataset.getKnowledgeMode())) {
            log.warn("当前知识库非客服模式，不支持手动问答编辑: {}", document.getDatasetId());
            return Boolean.FALSE;
        }

        // 1. 删除原有切片和向量
        this.removeSliceAndEmbeddingByDocumentId(dto.getDocumentId());

        // 2. 更新文档名称（使用问题作为名称）
        document.setName(dto.getQuestion());
        documentMapper.updateById(document);

        // 3. 构建ManualQaDTO并使用Handler重新创建切片
        ManualQaDTO manualQaDTO = new ManualQaDTO();
        manualQaDTO.setDatasetId(document.getDatasetId());
        manualQaDTO.setQuestion(dto.getQuestion());
        manualQaDTO.setAnswer(dto.getAnswer());
        manualQaDTO.setImages(dto.getImages());
        manualQaDTO.setSimilarQuestions(dto.getSimilarQuestions());

        AiDocumentDTO documentDTO = new AiDocumentDTO();
        documentDTO.setDatasetId(document.getDatasetId());
        documentDTO.setSourceType(SourceTypeEnums.MANUAL_QA.getType());
        documentDTO.setManualQa(manualQaDTO);

        // 使用ManualQaSourceTypeHandler创建切片
        manualQaSourceTypeHandler.saveSlice(document, documentDTO);

        // 4. 触发向量化处理
        this.embedSlice(document, SliceStatusEnums.UNSLICED);

        log.info("手动问答更新成功: documentId={}, question={}", dto.getDocumentId(), dto.getQuestion());
        return Boolean.TRUE;
    }

}
