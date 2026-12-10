package com.shiwensoft.frame.aigc.support.liteflow.document;

import com.shiwensoft.frame.aigc.constant.SourceTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiDocumentDTO;
import com.shiwensoft.frame.aigc.dto.ManualQaDTO;
import com.shiwensoft.frame.aigc.dto.ManualQaUpdateDTO;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.service.AiDocumentService;
import com.shiwensoft.frame.aigc.support.liteflow.document.context.DocumentContext;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.flow.LiteflowResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 文档处理服务
 * <p>
 * 基于 LiteFlow 规则引擎的文档处理服务，支持多种文档来源和处理流程
 *
 * @author frame
 * @date 2025/12/18
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentProcessService {

    private final FlowExecutor flowExecutor;

    private final AiDocumentService aiDocumentService;

    private final AiDatasetMapper datasetMapper;

    /**
     * 处理文件上传
     * <p>
     * 执行文件上传处理流程：接收 → 解析 → 切片 → 增强 → 向量化
     *
     * @param dto 文档DTO
     */
    @Async
    public void processUpload(AiDocumentDTO dto, Long tenantId) {
        TenantBroker.runAs(tenantId, t -> {
            log.info("开始处理文件上传: {}", dto.getFiles().get(0).getName());

            DocumentContext context = new DocumentContext();
            context.setInputPayload(dto);

            LiteflowResponse response = flowExecutor.execute2Resp(DocumentNodeConstants.CHAIN_UPLOAD_DOCUMENT, null,
                    context);

            handleResponse(response, "文件上传");
        });
    }

    /**
     * 处理文本录入
     * <p>
     * 执行文本录入处理流程：接收 → 切片 → 增强 → 向量化
     *
     * @param dto 文档DTO
     */
    @Async
    public void processText(AiDocumentDTO dto, Long tenantId) {
        TenantBroker.runAs(tenantId, t -> {
            log.info("开始处理文本录入: {}", dto.getName());

            DocumentContext context = new DocumentContext();
            context.setInputPayload(dto);

            LiteflowResponse response = flowExecutor.execute2Resp(DocumentNodeConstants.CHAIN_TEXT_INPUT, null, context);

            handleResponse(response, "文本录入");
        });
    }

    /**
     * 处理 Excel QA 导入
     * <p>
     * 执行 Excel QA 导入流程：接收 → 解析Excel → 创建QA切片 → 向量化
     *
     * @param dto 文档DTO
     */
    @Async
    public void processExcelQa(AiDocumentDTO dto, Long tenantId) {
        TenantBroker.runAs(tenantId, t -> {
            log.info("开始处理 Excel QA: {}", dto.getFiles().get(0).getName());

            DocumentContext context = new DocumentContext();
            context.setInputPayload(dto);

            LiteflowResponse response = flowExecutor.execute2Resp(DocumentNodeConstants.CHAIN_EXCEL_QA, null, context);

            handleResponse(response, "Excel QA");
        });
    }

    /**
     * 处理手动问答
     * <p>
     * 执行手动问答处理流程：校验 → 接收 → 创建QA切片 → 向量化
     *
     * @param dto 文档DTO（包含 ManualQaDTO）
     */
    @Async
    public void processManualQa(AiDocumentDTO dto, Long tenantId) {
        TenantBroker.runAs(tenantId, t -> {
            ManualQaDTO manualQa = dto.getManualQa();
            log.info("开始处理手动问答: {}", manualQa.getQuestion());

            DocumentContext context = new DocumentContext();
            context.setInputPayload(dto);

            // 转换为 QA 列表
            DocumentContext.QaItem qaItem = new DocumentContext.QaItem();
            qaItem.setQuestion(manualQa.getQuestion());
            qaItem.setAnswer(manualQa.getAnswer());
            qaItem.setSimilarQuestions(manualQa.getSimilarQuestions());
            context.setQaList(List.of(qaItem));

            LiteflowResponse response = flowExecutor.execute2Resp(DocumentNodeConstants.CHAIN_MANUAL_QA, null, context);

            handleResponse(response, "手动问答");
        });
    }

    /**
     * 更新手动问答
     * <p>
     * 执行手动问答更新流程：加载文档 → 校验 → 清除旧数据 → 创建QA切片 → 向量化
     *
     * @param dto 手动问答更新DTO
     */
    @Async
    public void updateManualQa(ManualQaUpdateDTO dto, Long tenantId) {
        TenantBroker.runAs(tenantId, t -> {
            log.info("开始更新手动问答: documentId={}, question={}", dto.getDocumentId(), dto.getQuestion());

            DocumentContext context = new DocumentContext();
            context.setDocumentId(dto.getDocumentId());

            // 转换为 QA 列表
            DocumentContext.QaItem qaItem = new DocumentContext.QaItem();
            qaItem.setQuestion(dto.getQuestion());
            qaItem.setAnswer(dto.getAnswer());
            qaItem.setSimilarQuestions(dto.getSimilarQuestions());
            context.setQaList(List.of(qaItem));

            LiteflowResponse response = flowExecutor.execute2Resp(DocumentNodeConstants.CHAIN_UPDATE_MANUAL_QA, null,
                    context);

            handleResponse(response, "手动问答更新");
        });
    }

    /**
     * 处理异步解析回调
     * <p>
     * 异步解析（AI解析、OCR）完成后的回调处理
     *
     * @param rawContent 解析后的原始内容
     * @param success    是否成功
     * @param error      错误信息（如果失败）
     */
    public void processAsyncCallback(String parserType, AiDocumentEntity documentEntity, String rawContent, boolean success, String error) {
        processAsyncCallback(parserType, documentEntity, rawContent, null, success, error);
    }

    /**
     * 处理异步解析回调
     * @param parserType 解析器类型
     * @param documentEntity 文档实体
     * @param rawContent 解析后的原始内容
     * @param contentList 已解析好的切片内容列表
     * @param success 是否成功
     * @param error 错误信息
     */
    public void processAsyncCallback(String parserType, AiDocumentEntity documentEntity, String rawContent,
            List<String> contentList, boolean success, String error) {
        log.info("处理异步解析回调: documentId={}, success={}", documentEntity.getId(), success);

        DocumentContext context = new DocumentContext();
        context.setDocumentId(documentEntity.getId());
        context.setRawContent(rawContent);
        context.setContentList(contentList);
        context.setParserType(parserType);
        if (success) {
            context.setParseSuccess(true);
        } else {
            context.setParseError(error);
        }

        TenantBroker.runAs(documentEntity.getTenantId(), t -> {
            LiteflowResponse response = flowExecutor.execute2Resp(DocumentNodeConstants.CHAIN_ASYNC_CALLBACK, null,
                    context);
            handleResponse(response, "异步回调");
        });
    }

    /**
     * 知识库不存在时同步删除孤儿文档及其切片。
     *
     * @param documentId 文档ID，不能为 {@code null}
     * @return {@code true} 已删除孤儿文档；{@code false} 文档不存在或知识库仍存在，未删除
     * @throws RuntimeException 当删除文档或切片失败时抛出
     */
    public boolean removeOrphanDocumentIfDatasetMissing(Long documentId) {
        AiDocumentEntity document = aiDocumentService.getById(documentId);
        if (document == null || datasetMapper.selectById(document.getDatasetId()) != null) {
            return false;
        }
        aiDocumentService.removeDocumentAndSliceBatchByIds(List.of(documentId));
        log.warn("知识库不存在，已删除孤儿文档及切片: documentId={}, datasetId={}", documentId,
                document.getDatasetId());
        return true;
    }

    /**
     * 重试文档处理。
     * <p>
     * 知识库不存在时删除孤儿文档及其切片，不再执行重试流程。
     * 根据文档来源类型智能选择重试流程：
     * - 手动问答(5)：从切片恢复QA数据后重新向量化
     * - Excel QA(3)：重新解析Excel并创建切片
     * - 其他类型：重新解析文档→切片→向量化
     *
     * @param documentId 文档ID，不能为 {@code null}
     * @param tenantId 租户ID，不能为 {@code null}，用于 {@link TenantBroker#runAs} 切换租户上下文
     * @throws TenantBroker.TenantBrokerExceptionWrapper 租户切换后的业务失败时抛出，cause 为原始异常；删除孤儿文档失败时同样包装抛出
     */
    @Async
    public void retryDocument(Long documentId, Long tenantId) {
        TenantBroker.runAs(tenantId, t -> {
            log.info("开始重试文档处理: documentId={}", documentId);

            if (removeOrphanDocumentIfDatasetMissing(documentId)) {
                return;
            }

            // 先查询文档获取来源类型
            AiDocumentEntity document = aiDocumentService.getById(documentId);
            if (document == null) {
                log.error("重试文档处理失败: 文档不存在, documentId={}", documentId);
                return;
            }

            DocumentContext context = new DocumentContext();
            context.setDocumentId(documentId);

            // 根据来源类型选择重试流程
            String chainName;
            String sourceType = document.getSourceType();
            if (SourceTypeEnums.MANUAL_QA.getType().equals(sourceType)) {
                chainName = DocumentNodeConstants.CHAIN_RETRY_MANUAL_QA;
            } else if (SourceTypeEnums.QA.getType().equals(sourceType)) {
                chainName = DocumentNodeConstants.CHAIN_RETRY_EXCEL_QA;
            } else {
                chainName = DocumentNodeConstants.CHAIN_RETRY_DOCUMENT;
            }

            log.info("文档 {} 来源类型: {}, 使用重试流程: {}", document.getName(), sourceType, chainName);

            LiteflowResponse response = flowExecutor.execute2Resp(chainName, null, context);

            handleResponse(response, "重试处理");
        });
    }

    /**
     * 更新切片
     * <p>
     * 执行切片更新流程：加载上下文 → 更新切片数据 → 重新向量化 → 标记完成
     *
     * @param aiSlice 待更新的切片实体
     */
    @Async
    public void processSliceUpdate(AiSliceEntity aiSlice, Long tenantId) {
        TenantBroker.runAs(tenantId, t -> {
            log.info("开始更新切片: sliceId={}", aiSlice.getSliceId());

            DocumentContext context = new DocumentContext();
            context.setUpdateSlice(aiSlice);

            LiteflowResponse response = flowExecutor.execute2Resp(DocumentNodeConstants.CHAIN_UPDATE_SLICE, null, context);

            handleResponse(response, "切片更新");
        });
    }

    /**
     * 处理响应结果
     *
     * @param response 流程响应
     * @param flowName 流程名称
     */
    private void handleResponse(LiteflowResponse response, String flowName) {
        if (response.isSuccess()) {
            DocumentContext context = response.getContextBean(DocumentContext.class);
            log.info("{} 流程执行成功，耗时: {} ms，阶段状态: {}", flowName, context.getDuration(), context.getStageStatus());

            // 保存阶段状态到文档
            if (context.getDocumentId() != null && context.getStageStatusJson() != null) {
                aiDocumentService.lambdaUpdate()
                        .eq(AiDocumentEntity::getId, context.getDocumentId())
                        .set(AiDocumentEntity::getProcessStage, context.getStageStatusJson())
                        .update();
            }
        } else {
            log.error("{} 流程执行失败: {}", flowName, response.getMessage(), response.getCause());
        }
    }

}
