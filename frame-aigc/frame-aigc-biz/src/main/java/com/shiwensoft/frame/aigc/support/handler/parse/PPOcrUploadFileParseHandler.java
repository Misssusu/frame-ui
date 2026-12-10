package com.shiwensoft.frame.aigc.support.handler.parse;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.constant.FileParserStatusEnums;
import com.shiwensoft.frame.aigc.constant.FileTypeEnums;
import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.dto.PPOcrJobResponseDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Objects;

/**
 * PaddleOCR 异步版面解析处理器
 * <p>
 * 该处理器使用新版 PaddleOCR 云端异步 API（/api/v2/ocr/jobs）对 PDF 和图片文档进行版面分析和 OCR 识别。
 * 采用异步处理模式，先通过 multipart/form-data 上传文件提交 Job，然后返回 jobId 供定时任务轮询解析结果。
 * 支持 PDF、PNG、JPG、JPEG 格式，输出 Markdown 格式的结构化内容。
 *
 * @author frame
 * @date 2025/12/26
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PPOcrUploadFileParseHandler implements UploadFileParseHandler {

    public static final String TASK_PREFIX = "ppocr:";

    public static final String JOB_API_PATH = "/api/v2/ocr/jobs";

    public static final String DEFAULT_JOB_URL = "https://paddleocr.aistudio-app.com/api/v2/ocr/jobs";

	private static final String MODEL_NAME = "PaddleOCR-VL-1.5";

	private final AiDatasetParseModelResolver parseModelResolver;

	/**
	 * 检查是否支持处理指定类型的文件
	 *
	 * @param aiDataset      数据集实体
	 * @param documentEntity 文档实体
	 * @return 如果支持且服务已启用返回true
	 */
	@Override
	public boolean supports(AiDatasetEntity aiDataset, AiDocumentEntity documentEntity) {
		if (!parseModelResolver.matchesParser(aiDataset, ModelSupportEnums.PPOCR)) {
			return false;
		}

		AiModelEntity modelEntity = SpringUtil.getBean(ModelProvider.class)
			.getByModelName(ModelSupportEnums.PPOCR.getCode());
		if (Objects.isNull(modelEntity)) {
			return false;
		}

		String extName = FileUtil.extName(documentEntity.getFileUrl());
		return FileTypeEnums.PDF.getType().equals(extName) || FileTypeEnums.PNG.getType().equals(extName)
				|| FileTypeEnums.JPG.getType().equals(extName) || FileTypeEnums.JPEG.getType().equals(extName);
	}

	/**
	 * 提交文件到 PaddleOCR 异步 Job API 进行解析
	 * <p>
	 * 通过 multipart/form-data 上传文件，提交异步解析任务，返回 jobId 供后续轮询。
	 *
	 * @param documentEntity 文档实体
	 * @param inputStream    文件输入流
	 * @param extName        文件扩展名
	 * @return 包含 ASYNC_PARSING 状态和 jobId 的 Pair 对象
	 */
	@Override
	public Pair<FileParserStatusEnums, String> file2String(AiDocumentEntity documentEntity, InputStream inputStream,
			String extName) {
		try {
			AiModelEntity modelEntity = SpringUtil.getBean(ModelProvider.class)
				.getByModelName(ModelSupportEnums.PPOCR.getCode());

			// 读取文件字节
			byte[] fileBytes = inputStream.readAllBytes();

			// 构建可选参数
			String optionalPayload = JSONUtil.toJsonStr(new LinkedHashMap<String, Object>() {
				{
					put("useDocOrientationClassify", false);
					put("useDocUnwarping", false);
					put("useChartRecognition", false);
				}
			});

            String url = normalizeJobUrl(modelEntity.getBaseUrl());
			String authToken = String.format("bearer %s", modelEntity.getApiKey());

			try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
				HttpPost post = new HttpPost(url);
				post.setHeader(HttpHeaders.AUTHORIZATION, authToken);

				MultipartEntityBuilder builder = MultipartEntityBuilder.create();
				builder.addBinaryBody("file", fileBytes, ContentType.APPLICATION_OCTET_STREAM,
						documentEntity.getName());
				builder.addTextBody("model", MODEL_NAME, ContentType.TEXT_PLAIN);
                builder.addTextBody("optionalPayload", optionalPayload, ContentType.TEXT_PLAIN);
				post.setEntity(builder.build());

				try (CloseableHttpResponse response = httpClient.execute(post)) {
					int statusCode = response.getCode();
					String responseBody = EntityUtils.toString(response.getEntity());

					if (statusCode != 200) {
						log.error("PaddleOCR 提交 Job 失败，状态码: {}, 文件: {}, 响应: {}", statusCode,
								documentEntity.getName(), responseBody);
						return Pair.of(FileParserStatusEnums.PARSE_FAIL,
								String.format("PaddleOCR 提交 Job 失败，状态码: %d", statusCode));
					}

					PPOcrJobResponseDTO jobResponse = JSONUtil.toBean(responseBody, PPOcrJobResponseDTO.class);
                    if (jobResponse.getCode() != null && jobResponse.getCode() != 0) {
                        String errorMsg = getResponseErrorMsg(jobResponse);
                        log.error("PaddleOCR 提交 Job 失败，文件: {}, 错误: {}", documentEntity.getName(), errorMsg);
                        return Pair.of(FileParserStatusEnums.PARSE_FAIL,
                                String.format("PaddleOCR 提交 Job 失败: %s", errorMsg));
                    }

					if (jobResponse.getData() != null && jobResponse.getData().getJobId() != null) {
						String jobId = jobResponse.getData().getJobId();
						log.info("PaddleOCR Job 提交成功，文件: {}, jobId: {}", documentEntity.getName(), jobId);
                        return Pair.of(FileParserStatusEnums.ASYNC_PARSING, TASK_PREFIX + jobId);
					}

                    String errorMsg = getResponseErrorMsg(jobResponse);
					log.error("PaddleOCR 提交 Job 失败，文件: {}, 错误: {}", documentEntity.getName(), errorMsg);
					return Pair.of(FileParserStatusEnums.PARSE_FAIL,
							String.format("PaddleOCR 提交 Job 失败: %s", errorMsg));
				}
			}
		}
		catch (Exception e) {
			log.error("PaddleOCR 服务异常，文件: {}, 错误: {}", documentEntity.getName(), e.getMessage(), e);
			return Pair.of(FileParserStatusEnums.PARSE_FAIL, String.format("PaddleOCR 提交 Job 失败: %s", e.getMessage()));
		}
	}

	/**
	 * 获取处理器的优先级顺序
	 * <p>
	 * 数值越大，优先级越高。该处理器的优先级为101，
	 * 高于 @link ImageOcrUploadFileParseHandler，以确保在支持的文件类型上优先使用 PaddleOCR 服务。
	 *
	 * @return 优先级值，101
	 */
	@Override
	public int getOrder() {
		return 101;
    }

    public static String normalizeJobUrl(String baseUrl) {
        String url = StrUtil.removeSuffix(StrUtil.blankToDefault(baseUrl, DEFAULT_JOB_URL).trim(), "/");
        if (url.endsWith(JOB_API_PATH)) {
            return url;
        }
        return url + JOB_API_PATH;
    }

    private String getResponseErrorMsg(PPOcrJobResponseDTO jobResponse) {
        if (StrUtil.isNotBlank(jobResponse.getMsg())) {
            return jobResponse.getMsg();
        }
        if (StrUtil.isNotBlank(jobResponse.getErrorMsg())) {
            return jobResponse.getErrorMsg();
        }
        return "未知错误";
	}

}
