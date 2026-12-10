package com.shiwensoft.frame.aigc.support.handler.parse;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.config.properties.MineruProperties;
import com.shiwensoft.frame.aigc.constant.FileParserStatusEnums;
import com.shiwensoft.frame.aigc.constant.FileTypeEnums;
import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.service.AiModelService;
import feign.form.ContentType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;

/**
 * Mineru 私有化文档解析处理器
 * <p>
 * 该处理器使用Mineru服务对多种格式的文档进行解析。Mineru是一个强大的文档解析服务，
 * 支持DOCX、PDF、PPTX、PPT、PNG、JPG、JPEG等多种格式。该处理器采用异步处理模式， 先上传文件到Mineru服务，然后返回批次ID供后续查询解析结果。
 *
 * @author frame
 * @date 2026/05/12
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MineruLocalUploadFileParseHandler implements UploadFileParseHandler {

    private final AiModelService aiModelService;

    private final AiKnowledgeProperties knowledgeProperties;

    private final AiDatasetParseModelResolver parseModelResolver;

    /**
     * 检查是否支持处理指定类型的文件
     * <p>
     * 首先检查Mineru服务是否启用，如果未启用则不支持任何文件。
     * 当Mineru服务启用时，支持处理DOCX、PDF、PPTX、PPT、PNG、JPG、JPEG等格式的文件。
     *
     * @param aiDataset      数据集实体
     * @param documentEntity 文档实体，包含文件信息
     * @return 如果支持该文件类型返回true，否则返回false
     */
    @Override
    public boolean supports(AiDatasetEntity aiDataset, AiDocumentEntity documentEntity) {
        if (!parseModelResolver.matchesParser(aiDataset, ModelSupportEnums.MINERU)) {
            return false;
        }

        AiModelService.MineruRuntimeConfig mineruConfig = aiModelService.resolveMineruRuntimeConfig();
        if (!mineruConfig.isLocal() || StrUtil.isBlank(mineruConfig.baseUrl())) {
            return false;
        }

        String contentType = FileUtil.extName(documentEntity.getFileUrl());
        return FileTypeEnums.DOCX.getType().equals(contentType) || FileTypeEnums.PDF.getType().equals(contentType)
                || FileTypeEnums.PPTX.getType().equals(contentType) || FileTypeEnums.PNG.getType().equals(contentType)
                || FileTypeEnums.PPT.getType().equals(contentType) || FileTypeEnums.JPG.getType().equals(contentType)
                || FileTypeEnums.JPEG.getType().equals(contentType);
    }

    /**
     * 将文件上传到Mineru服务并开始异步解析
     * <p>
     * 该方法执行以下步骤： 1. 创建文件信息并向Mineru服务申请上传链接 2. 使用获取到的上传链接将文件内容上传到Mineru服务 3.
     * 返回批次ID，后续可通过该ID查询解析结果
     * <p>
     * 注意：该方法返回AI_PARSING状态，表示文件正在异步解析中
     *
     * @param documentEntity 文档实体对象，包含文档信息
     * @param inputStream    文件输入流
     * @param extName        文件扩展名
     * @return 包含处理状态和批次ID/错误信息的Pair对象
     * @throws Exception 处理过程中可能抛出异常
     */
    @Override
    public Pair<FileParserStatusEnums, String> file2String(AiDocumentEntity documentEntity, InputStream inputStream,
                                                           String extName) {
        try {
            AiModelService.MineruRuntimeConfig mineruConfig = aiModelService.resolveMineruRuntimeConfig();
            if (!mineruConfig.isLocal() || StrUtil.isBlank(mineruConfig.baseUrl())) {
                throw new IllegalStateException("MinerU Local 服务未配置 Base URL");
            }

            // 上传文件
            String taskId = uploadFileToUrl(inputStream, mineruConfig.baseUrl());

            log.info("Mineru 文件上传完成，batchId: {}", taskId);
            return Pair.of(FileParserStatusEnums.ASYNC_PARSING, taskId);

        } catch (Exception e) {
            log.error("Mineru 服务异常，文件: {}, 错误: {}", documentEntity.getName(), e.getMessage());
            return Pair.of(FileParserStatusEnums.PARSE_FAIL, e.getMessage());
        }
    }

    /**
     * 上传文件到指定URL
     * <p>
     * 使用HTTP PUT方法将文件内容上传到Mineru服务提供的预签名URL。 该方法会检查响应状态码，确保文件上传成功。
     *
     * @param inputStream  文件输入流
     * @param baseUrl Mineru Local Base URL
     * @throws IOException 当读取文件流失败或上传失败时抛出
     */
    private String uploadFileToUrl(InputStream inputStream, String baseUrl) throws IOException {
        byte[] fileBytes;
        try {
            fileBytes = inputStream.readAllBytes();
        } catch (IOException e) {
            throw new IOException("读取文件流失败", e);
        }

        MineruProperties mineru = knowledgeProperties.getMineru();
        String url = StrUtil.removeSuffix(StrUtil.trim(baseUrl), "/") + "/extract-results/upload";
        String body = HttpRequest.post(url)
                .contentType(ContentType.MULTIPART.getHeader())
                .form("file", fileBytes, "file")
                .setConnectionTimeout(mineru.getConnectTimeout() * 1000)
                .setReadTimeout(mineru.getReadTimeout() * 1000)
                .execute()
                .body();

        log.debug("Mineru 本地解析任务提交响应: {}", body);

        String taskId = JSONUtil.parseObj(body).getStr("task_id");
        if (StrUtil.isBlank(taskId)) {
            throw new IOException("Mineru 本地解析任务提交失败，响应内容: " + body);
        }
        return taskId;
    }

    /**
     * 获取处理器的优先级顺序
     * <p>
     * 数值越大，优先级越高。该处理器的优先级为300，高于 Cloud（200），在多个处理器都支持同一文件类型时，本地模式优先于其他处理器。
     *
     * @return 优先级值，返回300
     */
    @Override
    public int getOrder() {
        return 300;
    }

}
