package com.shiwensoft.frame.aigc.support.handler.parse;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.json.JSONUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.FileParserStatusEnums;
import com.shiwensoft.frame.aigc.constant.FileTypeEnums;
import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.dto.MineruAgentParseRequestDTO;
import com.shiwensoft.frame.aigc.dto.MineruAgentParseResponseDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.classic.methods.HttpPut;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;

/**
 * Mineru Agent 轻量解析处理器
 *
 * @author frame
 * @date 2026/05/12
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MineruAgentUploadFileParseHandler implements UploadFileParseHandler {

    /**
     * 任务 ID 前缀，用于区分 Agent 轻量解析任务
     */
    public static final String TASK_PREFIX = "mineru-agent:";

    private final AiKnowledgeProperties knowledgeProperties;

    private final AiModelService aiModelService;

    private final ObjectMapper objectMapper;

    private final AiDatasetParseModelResolver parseModelResolver;

    /**
     * 检查是否支持处理指定类型的文件
     * <p>
     * 仅在 Mineru 配置为 AGENT 模式时生效，支持 DOCX、PDF、PPTX、PPT、PNG、JPG、JPEG 格式。
     *
     * @param aiDataset      数据集实体
     * @param documentEntity 文档实体，包含文件信息
     * @return 如果当前为 AGENT 模式且文件类型受支持返回 true，否则返回 false
     */
    @Override
    public boolean supports(AiDatasetEntity aiDataset, AiDocumentEntity documentEntity) {
        if (!parseModelResolver.matchesParser(aiDataset, ModelSupportEnums.MINERU)) {
            return false;
        }

        if (!aiModelService.resolveMineruRuntimeConfig().isAgent()) {
            return false;
        }

        String contentType = FileUtil.extName(documentEntity.getFileUrl());
        return FileTypeEnums.DOCX.getType().equals(contentType) || FileTypeEnums.PDF.getType().equals(contentType)
                || FileTypeEnums.PPTX.getType().equals(contentType) || FileTypeEnums.PNG.getType().equals(contentType)
                || FileTypeEnums.PPT.getType().equals(contentType) || FileTypeEnums.JPG.getType().equals(contentType)
                || FileTypeEnums.JPEG.getType().equals(contentType);
    }

    /**
     * 将文件上传至 Mineru Agent 并返回异步解析任务 ID
     * <p>
     * 先申请上传链接，再通过 PUT 上传文件内容，最终返回 ASYNC_PARSING 状态和带前缀的 taskId。
     *
     * @param documentEntity 文档实体
     * @param inputStream    文件输入流
     * @param extName        文件扩展名
     * @return 包含解析状态和任务标识的 Pair；异常时返回 PARSE_FAIL 和错误信息
     */
    @Override
    public Pair<FileParserStatusEnums, String> file2String(AiDocumentEntity documentEntity, InputStream inputStream,
                                                           String extName) {
        try {
            MineruAgentParseResponseDTO uploadUrlResult = applyUploadUrl(documentEntity);
            String taskId = uploadUrlResult.getData().getTaskId();
            String uploadUrl = uploadUrlResult.getData().getFileUrl();

            log.info("Mineru Agent 申请上传链接成功，taskId: {}, uploadUrl: {}", taskId, uploadUrl);
            uploadFileToUrl(inputStream, uploadUrl);
            log.info("Mineru Agent 文件上传完成，taskId: {}", taskId);
            return Pair.of(FileParserStatusEnums.ASYNC_PARSING, TASK_PREFIX + taskId);
        } catch (Exception e) {
            log.error("Mineru Agent 服务异常，文件: {}", documentEntity.getName(), e);
            return Pair.of(FileParserStatusEnums.PARSE_FAIL, e.getMessage());
        }
    }

    private MineruAgentParseResponseDTO applyUploadUrl(AiDocumentEntity documentEntity) {
        try {
            MineruAgentParseRequestDTO request = new MineruAgentParseRequestDTO();
            request.setFileName(documentEntity.getFileUrl());
            String body = HttpRequest.post(knowledgeProperties.getMineru().getAgentBaseUrl() + "/parse/file")
                    .body(objectMapper.writeValueAsString(request), "application/json")
                    .execute()
                    .body();

            MineruAgentParseResponseDTO result = JSONUtil.toBean(body, MineruAgentParseResponseDTO.class);
            validateUploadUrlResponse(result);
            return result;
        } catch (Exception e) {
            throw new CheckedException("Mineru Agent 申请上传链接时发生异常: " + e.getMessage(), e);
        }
    }

    private void validateUploadUrlResponse(MineruAgentParseResponseDTO result) {
        if (result == null || result.getCode() == null || result.getCode() != 0) {
            throw new CheckedException("Mineru Agent 申请上传链接失败: "
                    + (result != null && StrUtil.isNotBlank(result.getMsg()) ? result.getMsg() : "未知错误"));
        }
        if (result.getData() == null || StrUtil.isBlank(result.getData().getTaskId())
                || StrUtil.isBlank(result.getData().getFileUrl())) {
            throw new CheckedException("Mineru Agent 申请上传链接失败: 返回数据为空");
        }
    }

    private void uploadFileToUrl(InputStream inputStream, String uploadUrl) throws IOException {
        byte[] fileBytes;
        try {
            fileBytes = inputStream.readAllBytes();
        } catch (IOException e) {
            throw new IOException("读取文件流失败", e);
        }

        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpPut put = new HttpPut(uploadUrl);
            put.setEntity(new ByteArrayEntity(fileBytes, null));

            try (CloseableHttpResponse response = httpClient.execute(put)) {
                int statusCode = response.getCode();
                log.debug("Mineru Agent 文件上传响应状态码: {}", statusCode);
                if (statusCode != 200) {
                    throw new IOException(String.format("Mineru Agent 文件上传失败，状态码: %d", statusCode));
                }
            }
        }
    }

    /**
     * 处理器优先级，介于 Cloud（200）和 Local（300）之间
     *
     * @return 250
     */
    @Override
    public int getOrder() {
        return 250;
    }

}
