package com.shiwensoft.frame.aigc.support.liteflow.aiflow.service;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.lang.Dict;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiDifyNode;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import feign.Response;
import io.github.imfangs.dify.client.DifyClientFactory;
import io.github.imfangs.dify.client.DifyWorkflowClient;
import io.github.imfangs.dify.client.callback.WorkflowStreamCallback;
import io.github.imfangs.dify.client.enums.FileTransferMethod;
import io.github.imfangs.dify.client.enums.FileType;
import io.github.imfangs.dify.client.enums.ResponseMode;
import io.github.imfangs.dify.client.event.ErrorEvent;
import io.github.imfangs.dify.client.event.NodeFinishedEvent;
import io.github.imfangs.dify.client.event.WorkflowFinishedEvent;
import io.github.imfangs.dify.client.model.DifyConfig;
import io.github.imfangs.dify.client.model.file.FileInfo;
import io.github.imfangs.dify.client.model.file.FileUploadRequest;
import io.github.imfangs.dify.client.model.file.FileUploadResponse;
import io.github.imfangs.dify.client.model.workflow.WorkflowRunRequest;
import io.github.imfangs.dify.client.model.workflow.WorkflowRunResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.FluxSink;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Dify Workflow 服务封装
 * <p>
 * 提供 Dify Workflow API 的调用封装，支持流式和阻塞两种模式
 *
 * @author frame
 * @date 2025/12/22
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DifyWorkflowService {

    private static final int DEFAULT_TIMEOUT_SECONDS = 60;

    private static final int CONNECT_TIMEOUT_MILLIS = 5000;

    private static final int WRITE_TIMEOUT_MILLIS = 30000;

    /**
     * 远程文件服务，用于下载文件
     */
    private final RemoteFileService remoteFileService;

    /**
     * 执行 Dify Workflow (流式模式)
     *
     * @param config    节点配置
     * @param variables 输入变量
     * @return 流式内容
     */
    public Flux<String> runStream(AiDifyNode config, Dict variables) {
        return Flux.<String>create(sink -> {
            DifyWorkflowClient difyWorkflow = buildDifyWorkflowClient(config);
            WorkflowRunRequest request = buildWorkflowRunRequest(config, variables, ResponseMode.STREAMING);
            log.debug("执行 Dify Workflow (流式): baseUrl={}, inputs={}, files={}", config.getBaseUrl(),
                    request.getInputs().keySet(), request.getFiles().size());
            try {
                difyWorkflow.runWorkflowStream(request, new WorkflowStreamCallback() {
                    @Override
                    public void onNodeFinished(NodeFinishedEvent event) {
                        String content = extractStreamContent(event, config);
                        if (StrUtil.isNotBlank(content)) {
                            sink.next(content);
                        }
                    }

                    @Override
                    public void onWorkflowFinished(WorkflowFinishedEvent event) {
                        sink.complete();
                    }

                    @Override
                    public void onError(ErrorEvent event) {
                        sink.error(new RuntimeException(event.getMessage()));
                    }

                    @Override
                    public void onException(Throwable throwable) {
                        sink.error(throwable);
                    }
                });
            }
            catch (Exception e) {
                sink.error(e);
            }
            finally {
                difyWorkflow.close();
            }
        }, FluxSink.OverflowStrategy.BUFFER).filter(StrUtil::isNotBlank);
    }

    public String runBlocking(AiDifyNode config, Dict variables) {
        return runBlockingResult(config, variables).getStr(FlowConstant.CONTENT);
    }

    public Dict runBlockingResult(AiDifyNode config, Dict variables) {
        WorkflowRunResponse response = runWorkflow(config, variables);
        Map<String, Object> outputs = response.getData() != null ? response.getData().getOutputs() : null;
        String outputJson = outputs != null ? JSONUtil.toJsonStr(outputs) : StrUtil.EMPTY;
        return Dict.create()
                .set(FlowConstant.CONTENT, outputJson)
                .set(FlowConstant.RESULT, outputs)
                .set("workflowRunId", response.getWorkflowRunId())
                .set("taskId", response.getTaskId())
                .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
    }

    /**
     * 执行 Dify Workflow (阻塞模式)
     *
     * @param config    节点配置
     * @param variables 输入变量
     * @return 执行响应
     */
    public WorkflowRunResponse runWorkflow(AiDifyNode config, Dict variables) {
        DifyWorkflowClient difyWorkflow = buildDifyWorkflowClient(config);
        WorkflowRunRequest request = buildWorkflowRunRequest(config, variables, ResponseMode.BLOCKING);
        log.debug("执行 Dify Workflow (阻塞): baseUrl={}, inputs={}, files={}", config.getBaseUrl(),
                request.getInputs().keySet(), request.getFiles().size());
        try {
            return difyWorkflow.runWorkflow(request);
        }
        catch (Exception e) {
            throw new RuntimeException("Dify Workflow 调用失败: " + e.getMessage(), e);
        }
        finally {
            difyWorkflow.close();
        }
    }

    /**
     * 构建 DifyWorkflow 客户端
     *
     * @param config 节点配置
     * @return DifyWorkflow 客户端
     */
    private DifyWorkflowClient buildDifyWorkflowClient(AiDifyNode config) {
        int timeoutSeconds = config.getTimeoutSeconds() != null ? config.getTimeoutSeconds() : DEFAULT_TIMEOUT_SECONDS;
        DifyConfig difyConfig = DifyConfig.builder()
                .baseUrl(config.getBaseUrl())
                .apiKey(config.getApiKey())
                .connectTimeout(CONNECT_TIMEOUT_MILLIS)
                .readTimeout(timeoutSeconds * 1000)
                .writeTimeout(WRITE_TIMEOUT_MILLIS)
                .build();
        return DifyClientFactory.createWorkflowClient(difyConfig);
    }

    WorkflowRunRequest buildWorkflowRunRequest(AiDifyNode config, Dict variables, ResponseMode responseMode) {
        return WorkflowRunRequest.builder()
                .inputs(buildInputs(config, variables))
                .files(processFileMappings(config, variables))
                .responseMode(responseMode)
                .user(resolveUserId(config, variables))
                .build();
    }

    /**
     * 构建 Workflow 输入参数
     *
     * @param config    节点配置
     * @param variables 变量上下文
     * @return 输入参数 Map
     */
    private Map<String, Object> buildInputs(AiDifyNode config, Dict variables) {
        Map<String, Object> inputs = new HashMap<>();
        if (CollUtil.isEmpty(config.getInputs())) {
            return inputs;
        }
        for (AiDifyNode.DifyInput input : config.getInputs()) {
            String value = renderTemplate(input.getValue(), variables);
            inputs.put(input.getKey(), value);
        }
        return inputs;
    }

    /**
     * 渲染模板变量
     *
     * @param template  模板字符串
     * @param variables 变量上下文
     * @return 渲染后的字符串
     */
    private String renderTemplate(String template, Dict variables) {
        if (StrUtil.isBlank(template)) {
            return template;
        }
        try {
            return FreeMarkerKit.render(template, variables);
        }
        catch (Exception e) {
            log.warn("模板渲染失败: {}", template, e);
            return template;
        }
    }

    /**
     * 解析 Dify 用户标识
     *
     * @param config    节点配置
     * @param variables 变量上下文
     * @return 渲染后的用户标识
     */
    String resolveUserId(AiDifyNode config, Dict variables) {
        String userId = renderTemplate(config.getUserId(), variables);
        if (StrUtil.isBlank(userId)) {
            throw new IllegalArgumentException("Dify 用户标识不能为空");
        }
        return userId;
    }

    String extractStreamContent(NodeFinishedEvent event, AiDifyNode config) {
        if (event == null || event.getData() == null) {
            return StrUtil.EMPTY;
        }
        Map<String, Object> outputs = event.getData().getOutputs();
        String outputKey = StrUtil.blankToDefault(config.getOutputKey(), "text");
        String content = outputs != null ? MapUtil.getStr(outputs, outputKey) : null;
        return content == null ? StrUtil.EMPTY : content;
    }

    /**
     * 处理文件映射
     * <p>
     * 1. 渲染模板变量获取实际 URL
     * 2. 通过 RemoteFileService 下载文件
     * 3. 上传到 Dify 获取 file_id
     * 4. 构建 FileInfo 列表
     *
     * @param config    节点配置
     * @param variables 变量上下文
     * @return FileInfo 列表
     */
    private List<FileInfo> processFileMappings(AiDifyNode config, Dict variables) {
        List<AiDifyNode.DifyFileMapping> fileMappings = config.getFileMappings();
        if (CollUtil.isEmpty(fileMappings)) {
            return new ArrayList<>();
        }

        List<FileInfo> files = new ArrayList<>();

        for (AiDifyNode.DifyFileMapping fileMapping : fileMappings) {
            if (StrUtil.isBlank(fileMapping.getKey()) || StrUtil.isBlank(fileMapping.getValue())) {
                log.warn("文件映射配置不完整: key={}, value={}", fileMapping.getKey(), fileMapping.getValue());
                continue;
            }

            String fileUrl = renderTemplate(fileMapping.getValue(), variables);
            if (StrUtil.isBlank(fileUrl)) {
                log.warn("文件映射渲染结果为空: {}", fileMapping.getValue());
                continue;
            }

            try (Response response = remoteFileService.getFile(fileUrl);
                    InputStream inputStream = response.body().asInputStream()) {
                Optional<String> stringOptional = response.headers()
                        .get(HttpHeaders.CONTENT_DISPOSITION)
                        .stream()
                        .findFirst();
                String fileName = stringOptional.orElse(FileUtil.getName(fileUrl));
                String fileId = uploadFileToDify(config, inputStream, fileName, variables);
                FileInfo fileInfo = FileInfo.builder()
                        .transferMethod(FileTransferMethod.LOCAL_FILE)
                        .uploadFileId(fileId)
                        .type(resolveFileType(fileMapping.getType()))
                        .build();

                files.add(fileInfo);

                log.debug("文件上传到 Dify 成功: {} -> fileId={}, type={}", fileUrl, fileId, fileInfo.getType());
            }
            catch (Exception e) {
                log.error("处理文件映射失败: key={}, value={}", fileMapping.getKey(), fileMapping.getValue(), e);
                throw new RuntimeException("文件上传失败: " + e.getMessage(), e);
            }
        }

        return files;
    }

    /**
     * 上传文件到 Dify
     *
     * @param config      节点配置
     * @param inputStream 文件输入流
     * @param fileName    文件名
     * @param variables   变量上下文
     * @return Dify 文件 ID
     */
    private String uploadFileToDify(AiDifyNode config, InputStream inputStream, String fileName, Dict variables) {
        DifyWorkflowClient difyWorkflow = buildDifyWorkflowClient(config);
        String contentType = StrUtil.blankToDefault(FileUtil.getMimeType(fileName), "application/octet-stream");
        FileUploadRequest request = FileUploadRequest.builder()
                .user(resolveUserId(config, variables))
                .mediaType(MediaType.parse(contentType))
                .build();
        try {
            FileUploadResponse response = difyWorkflow.uploadFile(request, inputStream, fileName);
            return response.getId();
        }
        catch (Exception e) {
            throw new RuntimeException("Dify 文件上传失败: " + e.getMessage(), e);
        }
        finally {
            difyWorkflow.close();
        }
    }

    FileType resolveFileType(String fileType) {
        if ("image".equalsIgnoreCase(fileType)) {
            return FileType.IMAGE;
        }
        return FileType.DOCUMENT;
    }

}
