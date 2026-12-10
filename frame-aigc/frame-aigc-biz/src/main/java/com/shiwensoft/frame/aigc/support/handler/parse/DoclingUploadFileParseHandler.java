package com.shiwensoft.frame.aigc.support.handler.parse;

import ai.docling.serve.api.DoclingServeApi;
import ai.docling.serve.api.chunk.request.HybridChunkDocumentRequest;
import ai.docling.serve.api.chunk.request.options.HybridChunkerOptions;
import ai.docling.serve.api.chunk.response.Chunk;
import ai.docling.serve.api.chunk.response.ChunkDocumentResponse;
import ai.docling.serve.api.convert.request.ConvertDocumentRequest;
import ai.docling.serve.api.convert.request.options.*;
import ai.docling.serve.api.convert.request.source.FileSource;
import ai.docling.serve.api.convert.request.target.ZipTarget;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.lang.Pair;
import cn.hutool.http.HttpRequest;
import cn.hutool.json.JSONUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.constant.FileParserStatusEnums;
import com.shiwensoft.frame.aigc.constant.FileTypeEnums;
import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.dto.AiDocumentDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Docling 文档解析处理器
 * <p>
 * 使用 docling-java SDK 构建请求并调用 Docling Serve 服务。 文档转换采用异步提交 + 定时轮询模式（与 Mineru 一致）。
 * 文本切片通过 SDK 的 {@link DoclingServeApi#chunkSourceWithHybridChunker} 方法完成，
 * 失败时回退到 langchain4j 默认切片。 支持 PDF、DOCX、PPTX、XLSX、PNG、JPG、JPEG 等多种格式。
 *
 * @author frame
 * @date 2026/03/01
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DoclingUploadFileParseHandler implements UploadFileParseHandler {

    public static final String TASK_PREFIX = "docling:";

    private static final String DEFAULT_TOKENIZER = "BAAI/bge-large-zh-v1.5";

    private static final int DEFAULT_MAX_TOKENS = 500;

    private static final int HTTP_TIMEOUT_MS = 120_000;

    private static final Set<String> SUPPORTED_TYPES = Set.of(FileTypeEnums.PDF.getType(),
            FileTypeEnums.DOCX.getType(), FileTypeEnums.PPTX.getType(), FileTypeEnums.XLSX.getType(),
            FileTypeEnums.PNG.getType(), FileTypeEnums.JPG.getType(), FileTypeEnums.JPEG.getType());

    private final ModelProvider modelProvider;

    private final ObjectMapper objectMapper;

    private final AiDatasetParseModelResolver parseModelResolver;

    /**
     * 检查是否支持处理指定类型的文件
     * <p>
     * 从 ai_model 表查询 modelName="docling" 的记录，存在且 baseUrl 非空则支持。
     *
     * @param aiDataset      数据集实体
     * @param documentEntity 文档实体，包含文件信息
     * @return 如果支持该文件类型返回true，否则返回false
     */
    @Override
    public boolean supports(AiDatasetEntity aiDataset, AiDocumentEntity documentEntity) {
        if (!parseModelResolver.matchesParser(aiDataset, ModelSupportEnums.DOCLING)) {
            return false;
        }

        AiModelEntity modelEntity = modelProvider.getByModelName(ModelSupportEnums.DOCLING.getCode());

        if (Objects.isNull(modelEntity)) {
            return false;
        }

        String contentType = FileUtil.extName(documentEntity.getFileUrl());
        return SUPPORTED_TYPES.contains(contentType);
    }

    /**
     * 将文件提交到 Docling Serve 进行异步解析
     * <p>
     * 使用 SDK 构建 ConvertDocumentRequest，序列化后通过 HTTP POST 调用 /v1/convert/source/async
     * 端点提交异步任务，返回 taskId。
     *
     * @param documentEntity 文档实体对象，包含文档信息
     * @param inputStream    文件输入流
     * @param extName        文件扩展名
     * @return 包含处理状态和 "docling:{taskId}" 的 Pair 对象
     */
    @Override
    public Pair<FileParserStatusEnums, String> file2String(AiDocumentEntity documentEntity, InputStream inputStream,
                                                           String extName) {
        try {
            AiModelEntity doclingConfig = modelProvider.getByModelName(ModelSupportEnums.DOCLING.getCode());

            byte[] fileBytes = inputStream.readAllBytes();

            // 使用 SDK 构建请求对象
            ConvertDocumentRequest request = ConvertDocumentRequest.builder()
                    .source(FileSource.builder()
                            .filename(documentEntity.getName())
                            .base64String(Base64.getEncoder().encodeToString(fileBytes))
                            .build())
                    .options(ConvertDocumentOptions.builder()
                            .toFormat(OutputFormat.MARKDOWN)
                            .includeImages(true)
                            .imageExportMode(ImageRefMode.REFERENCED)
                            .pipeline(ProcessingPipeline.STANDARD)
                            .ocrEngine(OcrEngine.AUTO)
                            .tableMode(TableFormerMode.ACCURATE)
                            .pdfBackend(PdfBackend.DLPARSE_V4)
                            .doOcr(true)
                            .doTableStructure(true)
                            .build())
                    .target(ZipTarget.builder().build())
                    .build();

            // 序列化 SDK 请求对象，通过 HTTP POST 提交到异步端点（SDK 不提供仅提交任务的方法）
            String response;
            try (cn.hutool.http.HttpResponse resp = HttpRequest
                    .post(doclingConfig.getBaseUrl() + "/v1/convert/source/async")
                    .contentType("application/json")
                    .timeout(HTTP_TIMEOUT_MS)
                    .body(objectMapper.writeValueAsString(request))
                    .execute()) {
                response = resp.body();
            }

            String taskId = JSONUtil.parseObj(response).getStr("task_id");

            log.info("Docling 异步任务提交成功，taskId: {}", taskId);
            return Pair.of(FileParserStatusEnums.ASYNC_PARSING, TASK_PREFIX + taskId);

        } catch (Exception e) {
            log.error("Docling 服务异常，文件: {}, 错误: {}", documentEntity.getName(), e.getMessage());
            return Pair.of(FileParserStatusEnums.PARSE_FAIL, e.getMessage());
        }
    }

    /**
     * 将文本拆分成多个片段
     * <p>
     * 通过 Docling Java SDK 调用 Docling Serve 的 hybrid chunking 接口对 Markdown 文本进行语义切片。
     * 使用 {@link HybridChunkDocumentRequest} 构建请求，通过
     * {@link DoclingServeApi#chunkSourceWithHybridChunker} 执行切片。 如果 Docling
     * 服务调用失败，回退到 langchain4j 默认切片策略。
     *
     * @param documentEntity  文档实体对象
     * @param aiDatasetEntity 数据集实体对象，包含默认的片段大小配置
     * @param input           需要拆分的输入字符串（Markdown 格式）
     * @param documentDTO     文档数据传输对象，包含拆分策略配置
     * @return 拆分后的字符串片段列表
     */
    @Override
    public List<String> splitData(AiDocumentEntity documentEntity, AiDatasetEntity aiDatasetEntity, String input,
                                  AiDocumentDTO documentDTO) {
        try {
            AiModelEntity doclingConfig = modelProvider.getByModelName(ModelSupportEnums.DOCLING.getCode());
            if (Objects.isNull(doclingConfig)) {
                log.warn("Docling 配置不存在，回退到默认切片策略");
                return UploadFileParseHandler.super.splitData(documentEntity, aiDatasetEntity, input, documentDTO);
            }

            // 计算 max_tokens：优先使用 documentDTO 配置，否则使用数据集默认值
            int maxTokens = DEFAULT_MAX_TOKENS;
            if (Objects.nonNull(documentDTO) && documentDTO.getMaxSegmentSizeInTokens() > 0) {
                maxTokens = documentDTO.getMaxSegmentSizeInTokens();
            } else if (Objects.nonNull(aiDatasetEntity.getFragmentSize()) && aiDatasetEntity.getFragmentSize() > 0) {
                maxTokens = aiDatasetEntity.getFragmentSize();
            }

            // 构建文件名
            String filename = Objects.nonNull(documentEntity.getName()) ? documentEntity.getName() + ".md"
                    : "document.md";

            // 使用 SDK 构建 HybridChunkDocumentRequest
            HybridChunkDocumentRequest chunkRequest = HybridChunkDocumentRequest.builder()
                    .source(FileSource.builder()
                            .filename(filename)
                            .base64String(Base64.getEncoder().encodeToString(input.getBytes(StandardCharsets.UTF_8)))
                            .build())
                    .options(ConvertDocumentOptions.builder().fromFormat(InputFormat.MARKDOWN).doTableStructure(true).tableMode(TableFormerMode.ACCURATE).build())
                    .chunkingOptions(HybridChunkerOptions.builder()
                            .maxTokens(maxTokens)
                            .useMarkdownTables(true)
                            .tokenizer(DEFAULT_TOKENIZER)
                            .build())
                    .build();

            // 通过 SDK 调用 Docling Serve hybrid chunking 接口
            DoclingServeApi doclingApi = DoclingServeApi.builder()
                    .baseUrl(doclingConfig.getBaseUrl())
                    .connectTimeout(Duration.ofMillis(HTTP_TIMEOUT_MS))
                    .readTimeout(Duration.ofMillis(HTTP_TIMEOUT_MS))
                    .build();

            ChunkDocumentResponse chunkResponse = doclingApi.chunkSourceWithHybridChunker(chunkRequest);

            List<Chunk> chunks = chunkResponse.getChunks();
            if (chunks.isEmpty()) {
                log.warn("Docling 切片结果为空，文档: {}，回退到默认切片策略", documentEntity.getName());
                return UploadFileParseHandler.super.splitData(documentEntity, aiDatasetEntity, input, documentDTO);
            }

            List<String> result = chunks.stream()
                    .map(Chunk::getRawText)
                    .filter(text -> !Objects.requireNonNull(text).isBlank())
                    .toList();

            log.info("Docling hybrid chunking 完成，文档: {}，切片数: {}", documentEntity.getName(), result.size());
            return result;

        } catch (Exception e) {
            log.error("Docling 切片服务异常，文档: {}，错误: {}，回退到默认切片策略", documentEntity.getName(), e.getMessage());
            return UploadFileParseHandler.super.splitData(documentEntity, aiDatasetEntity, input, documentDTO);
        }
    }

    /**
     * 获取处理器的优先级顺序
     * <p>
     * 优先级为 299，低于 Mineru Local (300) 但高于 Mineru Cloud (200)。
     *
     * @return 优先级值，返回 299
     */
    @Override
    public int getOrder() {
        return 299;
    }

}
