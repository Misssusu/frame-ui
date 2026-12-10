package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.CharsetUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.ZipUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.HttpStatus;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.admin.api.utils.ByteArrayMultipartFile;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.config.properties.MineruProperties;
import com.shiwensoft.frame.aigc.constant.*;
import com.shiwensoft.frame.aigc.dto.*;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.service.*;
import com.shiwensoft.frame.aigc.support.handler.parse.*;
import com.shiwensoft.frame.aigc.support.liteflow.document.DocumentProcessService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.MarkdownUtil;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipFile;

/**
 * AI定时任务服务实现类
 * <p>
 * 处理文档解析、总结和切片的异步任务 支持OCR和Mineru解析结果的更新 提供失败任务的重试机制
 *
 * @author frame
 * @date 2024/6/16
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiTaskServiceImpl implements AiTaskService {

    /**
     * 文档服务
     */
    private final AiDocumentService documentService;

    /**
     * 切片服务
     */
    private final AiSliceService sliceService;

    /**
     * OCR助手服务
     */
    private final AiOCRAssistantService ocrAssistantService;

    /**
     * 文档处理服务（LiteFlow）
     */
    private final DocumentProcessService documentProcessService;

    /**
     * Mineru助手服务
     */
    private final AiMineruAssistantService mineruAssistantService;

    /**
     * 远程文件服务
     */
    private final RemoteFileService remoteFileService;

    /**
     * 模型提供者
     */
    private final ModelProvider modelProvider;

    /**
     * AI 知识库配置属性
     */
    private final AiKnowledgeProperties knowledgeProperties;

    /**
     * AI 模型服务
     */
    private final AiModelService aiModelService;

    /**
     * 更新 Mineru 解析结果
     * <p>
     * 该方法查询所有正在解析中且包含批次ID的文档，根据配置分发到云版本或本地版本的处理逻辑。
     * </p>
     */
    @Override
    public void updateMineruParseResult() {
        AiModelService.MineruRuntimeConfig mineruConfig = aiModelService.resolveMineruRuntimeConfig();

        // 查询 Mineru 异步解析中的文档，排除带专用前缀的 Docling 和 PaddleOCR 任务
        List<AiDocumentEntity> parsingDocumentList = documentService.list(Wrappers.<AiDocumentEntity>lambdaQuery()
                .eq(AiDocumentEntity::getSliceStatus, SliceStatusEnums.ASYNC_PARSING.getStatus())
                .isNotNull(AiDocumentEntity::getSliceFailReason)
                .notLikeRight(AiDocumentEntity::getSliceFailReason, DoclingUploadFileParseHandler.TASK_PREFIX)
                .notLikeRight(AiDocumentEntity::getSliceFailReason, PPOcrUploadFileParseHandler.TASK_PREFIX)
                .notLikeRight(AiDocumentEntity::getSliceFailReason, KnowhereUploadFileParseHandler.TASK_PREFIX));

        // 根据任务前缀和配置模式分发到不同的处理逻辑
        for (AiDocumentEntity documentEntity : parsingDocumentList) {
            String taskId = documentEntity.getSliceFailReason();
            if (StrUtil.startWith(taskId, MineruAgentUploadFileParseHandler.TASK_PREFIX)) {
                processMineruAgentResult(documentEntity, taskId);
                continue;
            }

            if (!mineruConfig.enabled()) {
                continue;
            }

            if (mineruConfig.isCloud()) {
                if (StrUtil.isBlank(mineruConfig.apiKey())) {
                    continue;
                }
                processMineruCloudResult(documentEntity, mineruConfig.apiKey());
                continue;
            }

            if (mineruConfig.isLocal()) {
                if (StrUtil.isBlank(mineruConfig.baseUrl())) {
                    continue;
                }
                processMineruLocalResult(documentEntity, mineruConfig.baseUrl());
            }
        }
    }

    /**
     * 处理 Mineru 解析失败的情况
     *
     * @param documentEntity 文档实体
     * @param errorMessage   错误信息
     */
    private void handleMineruParseFailed(AiDocumentEntity documentEntity, String errorMessage, String parserType) {
        // 通过 LiteFlow 异步回调流程处理失败
        documentProcessService.processAsyncCallback(parserType, documentEntity, null, false, errorMessage);
        log.error("Mineru 解析失败，文档ID: {}, 错误信息: {}", documentEntity.getId(), errorMessage);
    }

    /**
     * 处理 Mineru 解析成功后的流程
     *
     * @param documentEntity 文档实体
     * @param mdContent      解析后的 Markdown 内容
     */
    private void handleMineruParseSuccess(AiDocumentEntity documentEntity, String mdContent, String parserType) {
        // 通过 LiteFlow 异步回调流程处理
        documentProcessService.processAsyncCallback(parserType, documentEntity, mdContent, true, null);
    }

    /**
     * 下载并处理 Mineru Cloud 版本返回的 zip 文件
     *
     * @param zipUrl zip 文件下载地址
     * @return 处理后的 Markdown 内容
     */
    @SneakyThrows
    private String downloadAndProcessMineruZip(String zipUrl) {
        // 下载 zip 文件到临时目录
        File tempFile = FileUtil.createTempFile();
        HttpUtil.downloadFile(zipUrl, tempFile);

        // 使用 try-with-resources 自动关闭 ZipFile
        try (ZipFile zipFile = new ZipFile(tempFile)) {
            // 解压并读取 full.md 文件
            byte[] bytes = ZipUtil.unzipFileBytes(tempFile, "full.md");
            String mdContext = StrUtil.str(bytes, CharsetUtil.defaultCharsetName());

            // 为图片链接添加域名前缀
            String result = MarkdownUtil.addDomainPrefixToImages(mdContext, "/api/admin/sys-file/oss/file?fileName=");

            // 处理并上传图片资源
            for (String fileName : ZipUtil.listFileNames(zipFile, "images")) {
                byte[] imageBytes = ZipUtil.unzipFileBytes(tempFile, "images/" + fileName);
                remoteFileService.innerUpload(new ByteArrayMultipartFile(fileName, fileName, null, imageBytes), fileName);
            }

            return result;
        } finally {
            // ZipFile 已自动关闭，现在可以安全删除临时文件
            FileUtil.del(tempFile);
        }
    }

    /**
     * 处理 Mineru Local 版本的解析结果
     *
     * @param documentEntity 文档实体
     * @param baseUrl        Mineru Local Base URL
     */
    private void processMineruLocalResult(AiDocumentEntity documentEntity, String baseUrl) {
        MineruProperties mineru = knowledgeProperties.getMineru();
        String url = StrUtil.removeSuffix(StrUtil.trim(baseUrl), "/") + "/extract-results/batch/" + documentEntity.getSliceFailReason();
        String body = HttpRequest.get(url)
                .setConnectionTimeout(mineru.getConnectTimeout() * 1000)
                .setReadTimeout(mineru.getReadTimeout() * 1000)
                .execute()
                .body();
        MineruLocalResponseDTO localResponseDTO = JSONUtil.toBean(body, MineruLocalResponseDTO.class);
        if (Objects.isNull(localResponseDTO)) {
            return;
        }

        if (MineruParseStatusEnums.FAILED.getStatus().equals(localResponseDTO.getStatus())) {
            handleMineruParseFailed(documentEntity, localResponseDTO.getError(), MineruLocalUploadFileParseHandler.class.getSimpleName());
            return;
        }

        if (MineruParseStatusEnums.DONE.getStatus().equals(localResponseDTO.getStatus())) {
            handleMineruParseSuccess(documentEntity, localResponseDTO.getResult().getMd(), MineruLocalUploadFileParseHandler.class.getSimpleName());
        }
    }

    /**
     * 处理 Mineru Agent 轻量解析结果
     *
     * @param documentEntity 文档实体
     * @param prefixedTaskId 带前缀的任务 ID
     */
    private void processMineruAgentResult(AiDocumentEntity documentEntity, String prefixedTaskId) {
        String taskId = StrUtil.removePrefix(prefixedTaskId, MineruAgentUploadFileParseHandler.TASK_PREFIX);
        MineruAgentParseResponseDTO agentResponse = getMineruAgentResult(taskId);

        if (Objects.isNull(agentResponse) || agentResponse.getCode() == null || agentResponse.getCode() != 0) {
            String errorMessage = agentResponse != null ? agentResponse.getMsg() : "获取 Mineru Agent 解析结果失败";
            handleMineruParseFailed(documentEntity, errorMessage, MineruAgentUploadFileParseHandler.class.getSimpleName());
            return;
        }

        MineruAgentParseResponseDTO.AgentData data = agentResponse.getData();
        if (Objects.isNull(data)) {
            handleMineruParseFailed(documentEntity, "Mineru Agent 解析结果为空", MineruAgentUploadFileParseHandler.class.getSimpleName());
            return;
        }

        if (MineruParseStatusEnums.FAILED.getStatus().equals(data.getState())) {
            handleMineruParseFailed(documentEntity, data.getErrMsg(), MineruAgentUploadFileParseHandler.class.getSimpleName());
            return;
        }

        if (MineruParseStatusEnums.DONE.getStatus().equals(data.getState())) {
            String mdContent = downloadMineruAgentMarkdown(data.getMarkdownUrl());
            handleMineruParseSuccess(documentEntity, mdContent, MineruAgentUploadFileParseHandler.class.getSimpleName());
        }
    }

    /**
     * 查询 Mineru Agent 轻量解析结果
     *
     * @param taskId 轻量解析任务 ID
     * @return 轻量解析结果
     */
    private MineruAgentParseResponseDTO getMineruAgentResult(String taskId) {
        MineruProperties mineru = knowledgeProperties.getMineru();
        String body = HttpRequest.get(mineru.getAgentBaseUrl() + "/parse/" + taskId)
                .setConnectionTimeout(mineru.getConnectTimeout() * 1000)
                .setReadTimeout(mineru.getReadTimeout() * 1000)
                .execute()
                .body();
        return JSONUtil.toBean(body, MineruAgentParseResponseDTO.class);
    }

    /**
     * 下载 Mineru Agent 返回的 Markdown 内容
     *
     * @param markdownUrl Markdown 地址
     * @return Markdown 内容
     */
    private String downloadMineruAgentMarkdown(String markdownUrl) {
        if (StrUtil.isBlank(markdownUrl)) {
            throw new CheckedException("Mineru Agent Markdown 地址为空");
        }
        return HttpUtil.get(markdownUrl);
    }

    /**
     * 处理 Mineru Cloud 版本的解析结果
     *
     * @param documentEntity 文档实体
     * @param apiKey         Mineru Cloud API Key
     */
    private void processMineruCloudResult(AiDocumentEntity documentEntity, String apiKey) {
        // 获取云端解析结果
        MineruBatchResponseDTO batchResults = mineruAssistantService.getBatchResults(documentEntity.getSliceFailReason(),
                String.format("Bearer %s", apiKey));

        // 检查 API 调用是否成功
        if (Objects.isNull(batchResults) || batchResults.getCode() != 0) {
            String errorMessage = batchResults != null ? batchResults.getMsg() : "获取解析结果失败";
            handleMineruParseFailed(documentEntity, errorMessage, MineruCloudUploadFileParseHandler.class.getSimpleName());
            return;
        }

        // 获取第一个提取结果
        MineruBatchResponseDTO.ExtractResult extractResult = batchResults.getData().getExtractResult().get(0);

        // 检查解析状态
        if (MineruParseStatusEnums.FAILED.getStatus().equals(extractResult.getState())) {
            handleMineruParseFailed(documentEntity, extractResult.getErrMsg(), MineruCloudUploadFileParseHandler.class.getSimpleName());
            return;
        }

        // 处理解析成功的情况
        if (MineruParseStatusEnums.DONE.getStatus().equals(extractResult.getState())) {
            String mdContent = downloadAndProcessMineruZip(extractResult.getFullZipUrl());
            handleMineruParseSuccess(documentEntity, mdContent, MineruCloudUploadFileParseHandler.class.getSimpleName());
        }
    }

    /**
     * 更新 PaddleOCR 异步解析结果
     * <p>
     * 查询所有异步解析中的文档，轮询 PaddleOCR Job 状态，
     * 当 Job 完成时下载 JSONL 结果并提取 Markdown 内容。
     */
    @Override
    public void updatePPOcrParseResult() {
        // 获取 PaddleOCR 配置
        AiModelEntity ppOcrConfig = modelProvider.getByModelName(ModelSupportEnums.PPOCR.getCode());
        if (Objects.isNull(ppOcrConfig) || StrUtil.isBlank(ppOcrConfig.getApiKey())) {
            return;
        }

        // 查询全部 PaddleOCR 异步解析中的文档（sliceFailReason 格式为 ppocr:{jobId}）
        List<AiDocumentEntity> parsingDocumentList = documentService.list(Wrappers.<AiDocumentEntity>lambdaQuery()
                .eq(AiDocumentEntity::getSliceStatus, SliceStatusEnums.ASYNC_PARSING.getStatus())
                .isNotNull(AiDocumentEntity::getSliceFailReason)
                .likeRight(AiDocumentEntity::getSliceFailReason, PPOcrUploadFileParseHandler.TASK_PREFIX));

        for (AiDocumentEntity documentEntity : parsingDocumentList) {
            processPPOcrJobResult(documentEntity, ppOcrConfig);
        }
    }

    /**
     * 处理 PaddleOCR Job 的轮询结果
     *
     * @param documentEntity 文档实体（sliceFailReason 格式为 ppocr:{jobId}）
     * @param ppOcrConfig    PaddleOCR 模型配置
     */
    private void processPPOcrJobResult(AiDocumentEntity documentEntity, AiModelEntity ppOcrConfig) {
        final String parserType = PPOcrUploadFileParseHandler.class.getSimpleName();
        try {
            String jobId = documentEntity.getSliceFailReason().substring(PPOcrUploadFileParseHandler.TASK_PREFIX.length());
            String url = PPOcrUploadFileParseHandler.normalizeJobUrl(ppOcrConfig.getBaseUrl()) + "/" + jobId;
            String authToken = String.format("bearer %s", ppOcrConfig.getApiKey());

            HttpResponse response = HttpRequest.get(url)
                    .header("Authorization", authToken)
                    .execute();

            if (response.getStatus() != HttpStatus.HTTP_OK) {
                log.error("PaddleOCR 查询 Job 失败，状态码: {}, 文档ID: {}", response.getStatus(), documentEntity.getId());
                return;
            }

            PPOcrJobResponseDTO jobResponse = JSONUtil.toBean(response.body(), PPOcrJobResponseDTO.class);

            if (jobResponse.getData() == null) {
                log.error("PaddleOCR 查询 Job 返回数据为空，文档ID: {}", documentEntity.getId());
                return;
            }

            String state = jobResponse.getData().getState();

            if (PpOcrJobStatusEnums.FAILED.match(state)) {
                String errorMsg = jobResponse.getData().getErrorMsg() != null ? jobResponse.getData().getErrorMsg() : "未知错误";
                log.error("PaddleOCR 解析失败，文档ID: {}, 错误: {}", documentEntity.getId(), errorMsg);
                documentProcessService.processAsyncCallback(parserType, documentEntity, null, false, "PaddleOCR 解析失败: " + errorMsg);
                return;
            }

            if (PpOcrJobStatusEnums.DONE.match(state)) {
                String jsonUrl = jobResponse.getData().getResultUrl() != null ? jobResponse.getData().getResultUrl().getJsonUrl() : null;
                if (StrUtil.isBlank(jsonUrl)) {
                    documentProcessService.processAsyncCallback(parserType, documentEntity, null, false, "PaddleOCR 解析完成但未返回结果 URL");
                    return;
                }

                // 下载 JSONL 并提取 Markdown 内容
                String mdContent = downloadAndProcessPPOcrJsonl(jsonUrl);
                if (StrUtil.isBlank(mdContent)) {
                    documentProcessService.processAsyncCallback(parserType, documentEntity, null, false, "PaddleOCR 解析完成但未提取到 Markdown 内容");
                    return;
                }
                log.info("PaddleOCR 解析成功，文档ID: {}, 内容长度: {}", documentEntity.getId(), mdContent.length());
                documentProcessService.processAsyncCallback(parserType, documentEntity, mdContent, true, null);
                return;
            }

            // pending / running 状态，继续等待下次轮询
            log.debug("PaddleOCR Job 状态: {}, 文档ID: {}", state, documentEntity.getId());

        } catch (Exception e) {
            log.error("PaddleOCR 轮询异常，文档ID: {}, 错误: {}", documentEntity.getId(), e.getMessage(), e);
        }
    }

    /**
     * 下载并处理 PaddleOCR 返回的 JSONL 结果文件
     * <p>
     * 每行 JSONL 包含一个页面的解析结果，提取其中的 Markdown 文本并拼接。
     *
     * @param jsonlUrl JSONL 文件下载地址
     * @return 拼接后的 Markdown 内容
     */
    private String downloadAndProcessPPOcrJsonl(String jsonlUrl) {
        String jsonlContent = HttpUtil.get(jsonlUrl);
        String[] lines = jsonlContent.strip().split("\n");

        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            line = line.strip();
            if (StrUtil.isBlank(line)) {
                continue;
            }

            PPOcrResponseDTO pageResponse = JSONUtil.toBean(line, PPOcrResponseDTO.class);
            String pageMarkdown = pageResponse.getAllMarkdownText();
            if (StrUtil.isNotBlank(pageMarkdown)) {
                sb.append(pageMarkdown);
                sb.append("\n\n");
            }
        }
        return sb.toString().trim();
    }

    /**
     * 更新文档总结
     */
    @Override
    public void updateDocumentSummary() {
        // 查询全部未总结的文档
        List<AiDocumentEntity> failSummaryDocumentList = documentService.list(Wrappers.<AiDocumentEntity>lambdaQuery()
                .eq(AiDocumentEntity::getSummaryStatus, SummaryStatusEnums.FAILED.getStatus()));

        for (AiDocumentEntity documentEntity : failSummaryDocumentList) {
            documentService.summaryDocument(documentEntity);
        }

    }

    /**
     * 更新文档切片
     * <p>
     * 查询向量化失败的切片，通过 LiteFlow 重试流程重新处理
     */
    @Override
    public void updateDocumentSlice() {
        List<AiSliceEntity> aiSliceEntityList = sliceService.list(Wrappers.<AiSliceEntity>lambdaQuery()
                .eq(AiSliceEntity::getSliceStatus, SliceStatusEnums.FAILED.getStatus()));

        if (CollUtil.isEmpty(aiSliceEntityList)) {
            return;
        }

        // 获取去重的文档ID列表
        List<Long> documentIds = aiSliceEntityList.stream().map(AiSliceEntity::getDocumentId).distinct().toList();

        // 通过 LiteFlow 重试流程处理
        for (Long documentId : documentIds) {
            documentProcessService.retryDocument(documentId, TenantContextHolder.getTenantId());
        }
    }

    /**
     * 更新 Docling 文档解析结果
     * <p>
     * 查询所有 sliceFailReason 以 "docling:" 开头的异步解析中文档，
     * 使用 Docling SDK 轮询任务状态，成功后下载 ZIP 并处理图片和 Markdown。
     */
    @Override
    public void updateDoclingParseResult() {
        // 获取 Docling 配置
        AiModelEntity doclingConfig = modelProvider.getByModelName(ModelSupportEnums.DOCLING.getCode());
        if (Objects.isNull(doclingConfig) || StrUtil.isBlank(doclingConfig.getBaseUrl())) {
            return;
        }

        // 查询 sliceFailReason 以 "docling:" 开头的异步解析中文档
        List<AiDocumentEntity> parsingDocumentList = documentService.list(Wrappers.<AiDocumentEntity>lambdaQuery()
                .eq(AiDocumentEntity::getSliceStatus, SliceStatusEnums.ASYNC_PARSING.getStatus())
                .likeRight(AiDocumentEntity::getSliceFailReason, DoclingUploadFileParseHandler.TASK_PREFIX));

        for (AiDocumentEntity documentEntity : parsingDocumentList) {
            processDoclingResult(documentEntity, doclingConfig);
        }
    }

    /**
     * 处理单个 Docling 任务的轮询结果
     *
     * @param documentEntity 文档实体（sliceFailReason 格式为 "docling:{taskId}"）
     * @param doclingConfig  Docling 模型配置
     */
    private void processDoclingResult(AiDocumentEntity documentEntity, AiModelEntity doclingConfig) {
        final String parserType = DoclingUploadFileParseHandler.class.getSimpleName();
        try {
            String taskId = documentEntity.getSliceFailReason().substring(DoclingUploadFileParseHandler.TASK_PREFIX.length());

            // 通过 HTTP 轮询任务状态
            String pollUrl = doclingConfig.getBaseUrl() + "/v1/status/poll/" + taskId;
            HttpResponse response = HttpRequest.get(pollUrl).execute();

            if (response.getStatus() != HttpStatus.HTTP_OK) {
                log.error("Docling 查询任务状态失败，状态码: {}, 文档ID: {}", response.getStatus(), documentEntity.getId());
                return;
            }

            JSONObject statusJson = JSONUtil.parseObj(response.body());
            String status = statusJson.getStr("task_status");

            if (DoclingTaskStatusEnums.FAILURE.match(status)) {
                String errorMsg = statusJson.getStr("error", "Docling 解析失败");
                log.error("Docling 解析失败，文档ID: {}, 错误: {}", documentEntity.getId(), errorMsg);
                documentProcessService.processAsyncCallback(parserType, documentEntity, null, false, errorMsg);
                return;
            }

            if (DoclingTaskStatusEnums.SUCCESS.match(status)) {
                // 通过 HTTP GET 下载 ZIP 结果
                String zipUrl = doclingConfig.getBaseUrl() + "/v1/result/" + taskId;
                String mdContent = downloadAndProcessDoclingZip(zipUrl);
                log.info("Docling 解析成功，文档ID: {}, 内容长度: {}", documentEntity.getId(), mdContent.length());
                documentProcessService.processAsyncCallback(parserType, documentEntity, mdContent, true, null);
                return;
            }

            // pending / started 状态，等待下次轮询
            log.debug("Docling 任务状态: {}, 文档ID: {}", status, documentEntity.getId());

        } catch (Exception e) {
            log.error("Docling 轮询异常，文档ID: {}, 错误: {}", documentEntity.getId(), e.getMessage(), e);
        }
    }

    /**
     * 下载并处理 Docling 返回的 ZIP 文件
     * <p>
     * ZIP 包含 Markdown 文件和 images 目录。解压后上传图片到文件服务，
     * 并替换 Markdown 中的图片引用路径。
     *
     * @param zipUrl ZIP 文件下载地址
     * @return 处理后的 Markdown 内容
     */
    @SneakyThrows
    private String downloadAndProcessDoclingZip(String zipUrl) {
        File tempFile = FileUtil.createTempFile();
        try {
            HttpUtil.downloadFile(zipUrl, tempFile);

            try (ZipFile zipFile = new ZipFile(tempFile)) {
                // 查找 Markdown 文件（Docling 输出的 .md 文件名可能不固定）
                String mdFileName = ZipUtil.listFileNames(zipFile, "").stream()
                        .filter(name -> name.endsWith(".md"))
                        .findFirst()
                        .orElse("output.md");

                byte[] bytes = ZipUtil.unzipFileBytes(tempFile, mdFileName);
                String mdContent = StrUtil.str(bytes, CharsetUtil.defaultCharsetName());

                // 处理并上传图片资源
                for (String fileName : ZipUtil.listFileNames(zipFile, "artifacts")) {
                    byte[] imageBytes = ZipUtil.unzipFileBytes(tempFile, "artifacts/" + fileName);
                    remoteFileService.innerUpload(new ByteArrayMultipartFile(fileName, fileName, null, imageBytes), fileName);
                    mdContent = mdContent.replace("artifacts/" + fileName, "/api/admin/sys-file/oss/file?fileName=" + fileName);
                }

                // 使用 MarkdownUtil 统一替换图片路径（与 Mineru 一致）
                return mdContent;
            }
        } finally {
            FileUtil.del(tempFile);
        }
    }

    /**
     * 更新 Knowhere 文档解析结果
     * <p>
     * 查询所有 sliceFailReason 以 "knowhere:" 开头的异步解析中文档，
     * 使用 Knowhere 官方 API 轮询任务状态，成功后下载 ZIP 并读取 chunks.json。
     */
    @Override
    public void updateKnowhereParseResult() {
        AiModelEntity knowhereConfig = modelProvider.getByModelName(ModelSupportEnums.KNOWHERE.getCode());
        if (Objects.isNull(knowhereConfig) || StrUtil.isBlank(knowhereConfig.getApiKey())) {
            return;
        }

        List<AiDocumentEntity> parsingDocumentList = documentService.list(Wrappers.<AiDocumentEntity>lambdaQuery()
                .eq(AiDocumentEntity::getSliceStatus, SliceStatusEnums.ASYNC_PARSING.getStatus())
                .isNotNull(AiDocumentEntity::getSliceFailReason)
                .likeRight(AiDocumentEntity::getSliceFailReason, KnowhereUploadFileParseHandler.TASK_PREFIX));

        for (AiDocumentEntity documentEntity : parsingDocumentList) {
            processKnowhereResult(documentEntity, knowhereConfig);
        }
    }

    /**
     * 处理单个 Knowhere Job 的轮询结果。
     *
     * @param documentEntity 文档实体（sliceFailReason 格式为 "knowhere:{jobId}"）
     * @param knowhereConfig Knowhere 模型配置
     */
    private void processKnowhereResult(AiDocumentEntity documentEntity, AiModelEntity knowhereConfig) {
        final String parserType = KnowhereUploadFileParseHandler.class.getSimpleName();
        try {
            String jobId = StrUtil.removePrefix(documentEntity.getSliceFailReason(),
                    KnowhereUploadFileParseHandler.TASK_PREFIX);
            String pollUrl = KnowhereUploadFileParseHandler.normalizeJobApiUrl(knowhereConfig.getBaseUrl())
                    + StrUtil.SLASH + jobId;

            try (HttpResponse response = HttpRequest.get(pollUrl)
                    .header("Authorization", KnowhereUploadFileParseHandler.bearerToken(knowhereConfig.getApiKey()))
                    .execute()) {

                if (response.getStatus() == HttpStatus.HTTP_TOO_MANY_REQUESTS) {
                    log.warn("Knowhere 查询 Job 触发限流，文档ID: {}, jobId: {}", documentEntity.getId(), jobId);
                    return;
                }

                if (response.getStatus() != HttpStatus.HTTP_OK) {
                    log.error("Knowhere 查询 Job 失败，状态码: {}, 文档ID: {}, 响应: {}", response.getStatus(),
                            documentEntity.getId(), response.body());
                    return;
                }

                JSONObject job = JSONUtil.parseObj(response.body());
                String status = job.getStr("status");

                if (KnowhereJobStatusEnums.FAILED.match(status)) {
                    String errorMessage = getKnowhereErrorMessage(job, "Knowhere 解析失败");
                    log.error("Knowhere 解析失败，文档ID: {}, 错误: {}", documentEntity.getId(), errorMessage);
                    documentProcessService.processAsyncCallback(parserType, documentEntity, null, false, errorMessage);
                    return;
                }

                if (KnowhereJobStatusEnums.DONE.match(status)) {
                    List<String> contentList = downloadAndProcessKnowhereZip(job);
                    if (CollUtil.isEmpty(contentList)) {
                        documentProcessService.processAsyncCallback(parserType, documentEntity, null, false,
                                "Knowhere 解析完成但未提取到 chunks.json");
                        return;
                    }

                    log.info("Knowhere 解析成功，文档ID: {}, 切片数: {}", documentEntity.getId(), contentList.size());
                    documentProcessService.processAsyncCallback(parserType, documentEntity, null, contentList, true, null);
                    return;
                }

                log.debug("Knowhere Job 状态: {}, 文档ID: {}", status, documentEntity.getId());
            }
        } catch (Exception e) {
            log.error("Knowhere 轮询异常，文档ID: {}, 错误: {}", documentEntity.getId(), e.getMessage(), e);
        }
    }

    /**
     * 下载 Knowhere 结果 ZIP，校验 checksum，读取 chunks.json 并生成切片内容列表。
     *
     * @param job Knowhere Job 响应
     * @return Knowhere 已切好的内容列表
     */
    @SneakyThrows
    private List<String> downloadAndProcessKnowhereZip(JSONObject job) {
        String resultUrl = job.getStr("result_url");
        if (StrUtil.isBlank(resultUrl)) {
            throw new CheckedException("Knowhere 结果下载地址为空");
        }

        byte[] zipBytes = HttpUtil.downloadBytes(resultUrl);
        verifyKnowhereChecksum(zipBytes, job.getJSONObject("result_checksum"));

        File tempFile = FileUtil.createTempFile();
        try {
            FileUtil.writeBytes(zipBytes, tempFile);
            byte[] chunksBytes = ZipUtil.unzipFileBytes(tempFile, "chunks.json");
            if (Objects.isNull(chunksBytes) || chunksBytes.length == 0) {
                throw new CheckedException("Knowhere 结果 ZIP 未包含 chunks.json");
            }
            String chunksJson = new String(chunksBytes, StandardCharsets.UTF_8);
            JSONArray chunks = getKnowhereChunks(chunksJson);
            Map<String, String> resourceUrlMap = uploadKnowhereReferencedResources(tempFile, chunks);
            return buildKnowhereContentList(chunks, resourceUrlMap);
        } finally {
            FileUtil.del(tempFile);
        }
    }

    /**
     * 上传 content 中实际引用到的 ZIP 内资源。
     *
     * @param tempFile ZIP 临时文件
     * @param chunks   chunks.json 中的 chunks 数组
     * @return 文件路径与 OSS 访问地址映射
     */
    private Map<String, String> uploadKnowhereReferencedResources(File tempFile, JSONArray chunks) {
        Map<String, String> resourceUrlMap = new HashMap<>();
        for (String zipPath : collectKnowhereReferencedFilePaths(chunks)) {
            byte[] resourceBytes = ZipUtil.unzipFileBytes(tempFile, zipPath);
            if (Objects.isNull(resourceBytes) || resourceBytes.length == 0) {
                continue;
            }

            String ossFileName = FileUtil.getName(zipPath);
            remoteFileService.innerUpload(new ByteArrayMultipartFile(ossFileName, ossFileName, null, resourceBytes),
                    ossFileName);
            String resourceUrl = buildOssFileUrl(ossFileName);
            resourceUrlMap.put(normalizeKnowhereZipPath(zipPath), resourceUrl);
            resourceUrlMap.put(ossFileName, resourceUrl);
        }

        return resourceUrlMap;
    }

    /**
     * 构建 OSS 文件访问地址。
     *
     * @param fileName OSS 文件名
     * @return sys-file 内网访问地址
     */
    private String buildOssFileUrl(String fileName) {
        return "/api/admin/sys-file/oss/file?fileName=" + fileName;
    }

    /**
     * 解析 chunks.json 文本并生成切片内容列表（无资源占位替换）。
     *
     * @param chunksJson chunks.json 原始文本
     * @return 切片内容列表
     */
    static List<String> buildKnowhereContentList(String chunksJson) {
        return buildKnowhereContentList(chunksJson, Map.of());
    }

    /**
     * 解析 chunks.json 文本并生成切片内容列表，按映射替换内容中的资源占位。
     *
     * @param chunksJson     chunks.json 原始文本
     * @param resourceUrlMap 资源占位与 OSS 地址映射
     * @return 切片内容列表
     */
    static List<String> buildKnowhereContentList(String chunksJson, Map<String, String> resourceUrlMap) {
        return buildKnowhereContentList(getKnowhereChunks(chunksJson), resourceUrlMap);
    }

    /**
     * 遍历 chunks 数组生成切片内容列表，替换资源占位并过滤空白内容。
     *
     * @param chunks         chunks.json 中的 chunks 数组
     * @param resourceUrlMap 资源占位与 OSS 地址映射
     * @return 切片内容列表
     */
    private static List<String> buildKnowhereContentList(JSONArray chunks, Map<String, String> resourceUrlMap) {
        if (Objects.isNull(chunks)) {
            return List.of();
        }

        List<String> contentList = new ArrayList<>();
        for (Object item : chunks) {
            JSONObject chunk = JSONUtil.parseObj(item);
            String content = replaceKnowhereContentReferences(chunk.getStr("content"), resourceUrlMap);
            content = StrUtil.trim(content);
            if (StrUtil.isBlank(content)) {
                continue;
            }
            contentList.add(content);
        }
        return contentList;
    }

    /**
     * 从 chunks.json 文本中取出 chunks 数组，兼容顶层为数组或包含 chunks 字段的对象两种结构。
     *
     * @param chunksJson chunks.json 原始文本
     * @return chunks 数组
     */
    private static JSONArray getKnowhereChunks(String chunksJson) {
        Object parsed = JSONUtil.parse(chunksJson);
        if (parsed instanceof JSONArray chunks) {
            return chunks;
        }
        return JSONUtil.parseObj(parsed).getJSONArray("chunks");
    }

    /**
     * 收集被任意 chunk 内容实际引用到的资源文件路径，避免上传未被引用的资源。
     *
     * @param chunks chunks.json 中的 chunks 数组
     * @return 去重后的被引用资源路径列表
     */
    static List<String> collectKnowhereReferencedFilePaths(JSONArray chunks) {
        if (Objects.isNull(chunks)) {
            return List.of();
        }

        List<String> contents = new ArrayList<>();
        for (Object item : chunks) {
            JSONObject chunk = JSONUtil.parseObj(item);
            String content = chunk.getStr("content");
            if (StrUtil.isNotBlank(content)) {
                contents.add(content);
            }
        }

        List<String> filePathList = new ArrayList<>();
        for (Object item : chunks) {
            JSONObject chunk = JSONUtil.parseObj(item);
            String filePath = getKnowhereFilePath(chunk);
            if (StrUtil.isBlank(filePath) || filePathList.contains(filePath)) {
                continue;
            }
            if (containsKnowhereContentReference(contents, filePath)) {
                filePathList.add(filePath);
            }
        }
        return filePathList;
    }

    /**
     * 取出单个 chunk 的 metadata.file_path 并归一化路径。
     *
     * @param chunk 单个 chunk 对象
     * @return 归一化后的资源路径，缺失时返回空串
     */
    private static String getKnowhereFilePath(JSONObject chunk) {
        JSONObject metadata = chunk.getJSONObject("metadata");
        if (Objects.isNull(metadata)) {
            return StrUtil.EMPTY;
        }
        return normalizeKnowhereZipPath(metadata.getStr("file_path"));
    }

    /**
     * 判断资源路径是否被任意内容以 [路径] 或 [文件名] 形式引用。
     *
     * @param contents 全部 chunk 内容
     * @param filePath 资源路径
     * @return 被引用返回 true
     */
    private static boolean containsKnowhereContentReference(List<String> contents, String filePath) {
        String normalizedFilePath = normalizeKnowhereZipPath(filePath);
        String fileName = FileUtil.getName(normalizedFilePath);
        return contents.stream().anyMatch(content -> StrUtil.contains(content, "[" + normalizedFilePath + "]")
                || StrUtil.contains(content, "[" + fileName + "]"));
    }

    /**
     * 将内容中的资源占位 [路径]/[文件名] 替换为对应的 OSS 访问地址。
     *
     * @param content        单个 chunk 内容
     * @param resourceUrlMap 资源占位与 OSS 地址映射
     * @return 替换后的内容
     */
    private static String replaceKnowhereContentReferences(String content, Map<String, String> resourceUrlMap) {
        if (StrUtil.isBlank(content) || resourceUrlMap.isEmpty()) {
            return content;
        }

        String result = content;
        for (Map.Entry<String, String> entry : resourceUrlMap.entrySet()) {
            result = StrUtil.replace(result, StrUtil.format("[{}]", entry.getKey()), StrUtil.format("![]({})", entry.getValue()));
        }
        return result;
    }

    /**
     * 归一化 ZIP 内资源路径，去除前导 "./" 和 "/"，空值返回空串。
     *
     * @param filePath 原始资源路径
     * @return 归一化后的路径
     */
    static String normalizeKnowhereZipPath(String filePath) {
        return StrUtil.removePrefix(StrUtil.removePrefix(StrUtil.blankToDefault(filePath, StrUtil.EMPTY), "./"),
                StrUtil.SLASH);
    }

    /**
     * 校验 Knowhere 返回的 sha256 checksum。
     *
     * @param zipBytes ZIP 字节
     * @param checksum checksum 响应对象
     */
    private void verifyKnowhereChecksum(byte[] zipBytes, JSONObject checksum) {
        if (Objects.isNull(checksum)) {
            return;
        }

        String algorithm = checksum.getStr("algorithm");
        String expected = checksum.getStr("value");
        if (StrUtil.isBlank(expected)) {
            return;
        }

        if (StrUtil.isNotBlank(algorithm) && !"sha256".equalsIgnoreCase(algorithm)) {
            log.warn("Knowhere 返回未知 checksum 算法: {}", algorithm);
            return;
        }

        String actual = DigestUtil.sha256Hex(zipBytes);
        if (!expected.equalsIgnoreCase(actual)) {
            throw new CheckedException("Knowhere 结果文件 checksum 校验失败");
        }
    }

    /**
     * 从 Knowhere Job 响应中取出错误信息，缺失时返回默认提示。
     *
     * @param job            Knowhere Job 响应
     * @param defaultMessage 默认错误提示
     * @return 错误信息
     */
    private String getKnowhereErrorMessage(JSONObject job, String defaultMessage) {
        JSONObject error = job.getJSONObject("error");
        if (Objects.nonNull(error) && StrUtil.isNotBlank(error.getStr("message"))) {
            return error.getStr("message");
        }
        return defaultMessage;
    }

}
