package com.shiwensoft.frame.aigc.support.handler.source;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.constant.SliceStatusEnums;
import com.shiwensoft.frame.aigc.constant.SourceTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiDocumentDTO;
import com.shiwensoft.frame.aigc.dto.ManualQaDTO;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.mapper.AiSliceMapper;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 手动问答文档处理器
 * <p>
 * 处理手动录入的问答对数据（仅客服模式可用）
 * 支持主问题、相似问法、答案附图等特性
 *
 * @author frame
 * @date 2024-12-16
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ManualQaSourceTypeHandler extends AbstractFileSourceTypeHandler {

    /**
     * 文档数据访问层
     */
    private final AiDocumentMapper documentMapper;

    /**
     * 切片数据访问层
     */
    private final AiSliceMapper sliceMapper;

    /**
     * 判断是否支持指定的源类型
     *
     * @param sourceType 源类型
     * @return 是否支持（仅支持手动问答类型）
     */
    @Override
    public boolean supports(String sourceType) {
        return SourceTypeEnums.MANUAL_QA.getType().equals(sourceType);
    }

    /**
     * 保存文档信息
     * <p>
     * 为手动问答创建虚拟文档记录（无实际文件）
     *
     * @param documentDTO 文档数据传输对象
     * @return 保存后的文档实体
     */
    @Override
    public AiDocumentEntity saveDocument(AiDocumentDTO documentDTO) {
        ManualQaDTO manualQa = documentDTO.getManualQa();

        // 创建文档记录
        AiDocumentEntity document = new AiDocumentEntity();
        document.setDatasetId(documentDTO.getDatasetId());
        document.setFileStatus(documentDTO.getFileStatus());
        document.setSourceType(SourceTypeEnums.MANUAL_QA.getType());

        // 设置文档名称（取问题前50个字符）
        String docName = StrUtil.subPre(manualQa.getQuestion(), 50);
        document.setName(docName);
        document.setFileType("manual");

        // 手动问答直接标记为已切片状态
        document.setSliceStatus(SliceStatusEnums.SLICED.getStatus());
        documentMapper.insert(document);

        return document;
    }

    /**
     * 保存问答切片
     * <p>
     * 为主问题和相似问法分别创建独立切片
     * 所有切片共享同一个 groupId，便于后续管理
     *
     * @param documentEntity 文档实体
     * @param documentDTO    文档数据传输对象
     */
    @Override
    public void saveSlice(AiDocumentEntity documentEntity, AiDocumentDTO documentDTO) {
        ManualQaDTO manualQa = documentDTO.getManualQa();

        // 生成问答组ID，主问题和相似问法共享
        Long groupId = IdUtil.getSnowflakeNextId();

        // 获取答案附图
        String[] images = null;
        if (CollUtil.isNotEmpty(manualQa.getImages())) {
            images = manualQa.getImages().toArray(new String[0]);
        }

        // 1. 创建主问题切片
        createSlice(documentEntity, manualQa.getQuestion(), manualQa.getAnswer(), images, groupId);

        // 2. 创建相似问法切片（每个独立 slice）
        if (CollUtil.isNotEmpty(manualQa.getSimilarQuestions())) {
            for (String similarQuestion : manualQa.getSimilarQuestions()) {
                if (StrUtil.isNotBlank(similarQuestion)) {
                    createSlice(documentEntity, similarQuestion.trim(), manualQa.getAnswer(), images, groupId);
                }
            }
        }

        // 更新文档切片数量
        long sliceCount = 1 + (CollUtil.isNotEmpty(manualQa.getSimilarQuestions())
                ? manualQa.getSimilarQuestions().stream().filter(StrUtil::isNotBlank).count() : 0);
        documentEntity.setSliceCount(sliceCount);
        documentMapper.updateById(documentEntity);
    }

    /**
     * 创建单个切片
     * <p>
     * Q&A 结构化存储：content 仅存问题，answerText 存答案
     * embedding 阶段直接向量化 content（问题），无需提取
     *
     * @param doc      文档实体
     * @param question 问题
     * @param answer   答案
     * @param images   答案附图
     * @param groupId  问答组ID
     */
    private void createSlice(AiDocumentEntity doc, String question, String answer, String[] images, Long groupId) {
        AiSliceEntity slice = new AiSliceEntity();
        slice.setDocumentId(doc.getId());
        // 切片名称取问题前50个字符
        slice.setName(StrUtil.subPre(question, 50));
        // content 仅存问题，便于直接向量化
        slice.setContent(question);
        slice.setImages(images);
        slice.setGroupId(groupId);
        // 答案独立存储
        slice.setAnswerText(answer);
        // 标记为待向量化状态
        slice.setSliceStatus(YesNoEnum.NO.getCode());
        slice.setCharCount((long) question.length());

        sliceMapper.insert(slice);
    }

    /**
     * 生成文档摘要
     * <p>
     * 手动问答不需要生成摘要，直接跳过
     *
     * @param documentEntity 文档实体
     * @param documentDTO    文档数据传输对象
     */
    @Override
    public void summaryDocument(AiDocumentEntity documentEntity, AiDocumentDTO documentDTO) {
        // 手动问答不需要摘要，跳过
        log.debug("手动问答文档不需要生成摘要，跳过: {}", documentEntity.getName());
    }

    /**
     * 为文档打标签
     * <p>
     * 手动问答不需要AI打标签，直接跳过
     *
     * @param documentEntity 文档实体对象
     * @param documentDTO    文档数据传输对象
     */
    @Override
    public void tagsDocument(AiDocumentEntity documentEntity, AiDocumentDTO documentDTO) {
        // 手动问答不需要AI打标签，跳过
        log.debug("手动问答文档不需要打标签，跳过: {}", documentEntity.getName());
    }

}
