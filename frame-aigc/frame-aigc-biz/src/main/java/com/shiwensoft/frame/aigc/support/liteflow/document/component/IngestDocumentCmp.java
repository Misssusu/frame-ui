package com.shiwensoft.frame.aigc.support.liteflow.document.component;

import cn.hutool.core.io.FileUtil;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.constant.SliceStatusEnums;
import com.shiwensoft.frame.aigc.constant.SourceTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiDocumentDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.support.liteflow.document.DocumentNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.document.context.DocumentContext;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import com.yomahub.liteflow.annotation.LiteflowMethod;
import com.yomahub.liteflow.core.NodeComponent;
import com.yomahub.liteflow.enums.LiteFlowMethodEnum;
import feign.Response;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;

/**
 * Ingest 阶段组件
 * <p>
 * 负责接收和保存文档元数据
 * 支持文件上传、文本录入、Excel QA、手动问答等多种来源
 *
 * @author frame
 * @date 2025/12/18
 */
@Slf4j
@LiteflowComponent
@RequiredArgsConstructor
public class IngestDocumentCmp {

    private final AiDocumentMapper documentMapper;

    private final AiDatasetMapper datasetMapper;

    private final RemoteFileService remoteFileService;

    /**
     * 接收文档 - 文件上传类型
     * <p>
     * 保存上传文件的元数据，设置解析状态
     */
    @SneakyThrows
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.INGEST_DOCUMENT)
    public void ingestDocument(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        ctx.markStageStart(DocumentNodeConstants.STAGE_INGEST);

        AiDocumentDTO dto = ctx.getInputPayload();
        AiDocumentEntity file = dto.getFiles().get(0);

        // 创建文档记录
        AiDocumentEntity document = new AiDocumentEntity();
        document.setId(dto.getId());
        document.setDatasetId(dto.getDatasetId());
        document.setFileStatus(dto.getFileStatus());
        document.setSourceType(dto.getSourceType());

        // 获取文件扩展名
        String extName = FileUtil.extName(file.getFileUrl());
        document.setFileType(extName);
        document.setName(file.getName());
        document.setFileUrl(file.getFileUrl());

        // 设置为 AI 解析中状态
        document.setSliceStatus(SliceStatusEnums.AI_PARSING.getStatus());

        documentMapper.insertOrUpdate(document);

        // 更新上下文
        document.setTenantId(TenantContextHolder.getTenantId());
        ctx.setDocumentEntity(document);
        ctx.setTenantId(document.getTenantId());
        ctx.setDocumentId(document.getId());
        ctx.setFileExtName(extName);

        // 加载知识库配置
        AiDatasetEntity datasetEntity = datasetMapper.selectById(dto.getDatasetId());
        ctx.setDatasetEntity(datasetEntity);

        // 下载文件流
        Response response = remoteFileService.getFile(document.getFileUrl());
        ctx.setFileInputStream(response.body().asInputStream());
        ctx.markStageEnd(DocumentNodeConstants.STAGE_INGEST, true);
        log.info("======= AI 正在处理文档：{} =======", document.getName());
    }

    /**
     * 接收文档 - 文本录入类型
     * <p>
     * 保存文本内容作为文档
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.INGEST_TEXT)
    public void ingestText(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        ctx.markStageStart(DocumentNodeConstants.STAGE_INGEST);

        AiDocumentDTO dto = ctx.getInputPayload();

        // 创建文档记录
        AiDocumentEntity document = new AiDocumentEntity();
        document.setId(dto.getId());
        document.setDatasetId(dto.getDatasetId());
        document.setSourceType(dto.getSourceType());
        document.setName(dto.getName());
        document.setSliceStatus(SliceStatusEnums.UNSLICED.getStatus());
        document.setCreateTime(LocalDateTime.now());

        documentMapper.insertOrUpdate(document);

        // 更新上下文
        ctx.setTenantId(TenantContextHolder.getTenantId());
        document.setTenantId(TenantContextHolder.getTenantId());
        ctx.setDocumentEntity(document);
        ctx.setDocumentId(document.getId());
        // 文本内容直接作为原始内容
        ctx.setRawContent(dto.getContent());

        // 加载知识库配置
        AiDatasetEntity datasetEntity = datasetMapper.selectById(dto.getDatasetId());
        ctx.setDatasetEntity(datasetEntity);

        ctx.markStageEnd(DocumentNodeConstants.STAGE_INGEST, true);
        log.info("======= AI 正在处理文本：{} =======", document.getName());
    }

    /**
     * 接收文档 - Excel QA 类型
     * <p>
     * 保存 Excel QA 文件的元数据
     */
    @SneakyThrows
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.INGEST_EXCEL_QA)
    public void ingestExcelQa(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        ctx.markStageStart(DocumentNodeConstants.STAGE_INGEST);

        AiDocumentDTO dto = ctx.getInputPayload();
        AiDocumentEntity file = dto.getFiles().get(0);

        // 创建文档记录
        AiDocumentEntity document = new AiDocumentEntity();
        document.setId(dto.getId());
        document.setDatasetId(dto.getDatasetId());
        document.setSourceType(SourceTypeEnums.QA.getType());
        document.setName(file.getName());
        document.setFileUrl(file.getFileUrl());
        document.setFileType(FileUtil.extName(file.getFileUrl()));
        document.setSliceStatus(SliceStatusEnums.AI_PARSING.getStatus());
        document.setCreateTime(LocalDateTime.now());

        documentMapper.insertOrUpdate(document);

        // 更新上下文
        ctx.setTenantId(TenantContextHolder.getTenantId());
        document.setTenantId(TenantContextHolder.getTenantId());
        ctx.setDocumentEntity(document);
        ctx.setDocumentId(document.getId());

        // 加载知识库配置
        AiDatasetEntity datasetEntity = datasetMapper.selectById(dto.getDatasetId());
        ctx.setDatasetEntity(datasetEntity);

        // 下载文件流
        Response response = remoteFileService.getFile(document.getFileUrl());
        ctx.setFileInputStream(response.body().asInputStream());

        ctx.markStageEnd(DocumentNodeConstants.STAGE_INGEST, true);
        log.info("======= AI 正在处理 Excel QA：{} =======", document.getName());
    }

    /**
     * 接收文档 - 手动问答类型
     * <p>
     * 保存手动录入的问答对
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.INGEST_MANUAL_QA)
    public void ingestManualQa(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        ctx.markStageStart(DocumentNodeConstants.STAGE_INGEST);

        AiDocumentDTO dto = ctx.getInputPayload();

        // 创建文档记录
        AiDocumentEntity document = new AiDocumentEntity();
        document.setId(dto.getId());
        document.setDatasetId(dto.getDatasetId());
        document.setSourceType(SourceTypeEnums.MANUAL_QA.getType());
        document.setName(dto.getManualQa().getQuestion());
        document.setFileType("manual");
        document.setSliceStatus(SliceStatusEnums.UNSLICED.getStatus());
        document.setCreateTime(LocalDateTime.now());

        documentMapper.insertOrUpdate(document);

        // 更新上下文
        ctx.setTenantId(TenantContextHolder.getTenantId());
        document.setTenantId(TenantContextHolder.getTenantId());
        ctx.setDocumentEntity(document);
        ctx.setDocumentId(document.getId());

        // 加载知识库配置
        AiDatasetEntity datasetEntity = datasetMapper.selectById(dto.getDatasetId());
        ctx.setDatasetEntity(datasetEntity);

        ctx.markStageEnd(DocumentNodeConstants.STAGE_INGEST, true);
        log.info("======= AI 正在处理手动问答：{} =======", document.getName());
    }

}
