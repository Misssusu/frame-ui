package com.shiwensoft.frame.aigc.support.handler.parse;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.constant.FileParserStatusEnums;
import com.shiwensoft.frame.aigc.constant.FileTypeEnums;
import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Knowhere 官方 API 文档解析处理器
 * <p>
 * 使用 Knowhere /v1/jobs 文件模式提交解析任务，上传文件到官方返回的预签名 URL，随后由定时任务轮询结果 ZIP。
 * ZIP 中的 chunks.json 结果由定时任务转换为 contentList 后进入下游切片流程。
 *
 * @author frame
 * @date 2026/06/20
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowhereUploadFileParseHandler implements UploadFileParseHandler {

	public static final String TASK_PREFIX = "knowhere:";

	public static final String DEFAULT_BASE_URL = "https://api.knowhereto.ai";

	public static final String JOB_API_PATH = "/v1/jobs";

	private static final int HTTP_TIMEOUT_MS = 120_000;

	private static final Set<String> SUPPORTED_TYPES = Set.of(FileTypeEnums.PDF.getType(),
			FileTypeEnums.DOCX.getType(), FileTypeEnums.XLSX.getType(), FileTypeEnums.PPTX.getType());

	private final ModelProvider modelProvider;

	private final AiDatasetParseModelResolver parseModelResolver;

	/**
	 * 检查是否启用 Knowhere 官方 API，并限制为官方当前支持的文档格式。
	 * @param aiDataset 数据集实体
	 * @param documentEntity 文档实体
	 * @return 支持且已配置 API Key 时返回 true
	 */
	@Override
	public boolean supports(AiDatasetEntity aiDataset, AiDocumentEntity documentEntity) {
		if (!parseModelResolver.matchesParser(aiDataset, ModelSupportEnums.KNOWHERE)) {
			return false;
		}

		AiModelEntity modelEntity = modelProvider.getByModelName(ModelSupportEnums.KNOWHERE.getCode());
		if (Objects.isNull(modelEntity) || StrUtil.isBlank(modelEntity.getApiKey())) {
			return false;
		}

		String extName = StrUtil.blankToDefault(FileUtil.extName(documentEntity.getFileUrl()), StrUtil.EMPTY)
			.toLowerCase(Locale.ROOT);
		return SUPPORTED_TYPES.contains(extName);
	}

	/**
	 * 创建 Knowhere file job，上传文件到官方返回的预签名 URL，并返回异步任务号。
	 * @param documentEntity 文档实体
	 * @param inputStream 文件输入流
	 * @param extName 文件扩展名
	 * @return 异步任务状态和 knowhere:{jobId}
	 */
	@Override
	public Pair<FileParserStatusEnums, String> file2String(AiDocumentEntity documentEntity, InputStream inputStream,
			String extName) {
		try {
			AiModelEntity knowhereConfig = modelProvider.getByModelName(ModelSupportEnums.KNOWHERE.getCode());
			if (Objects.isNull(knowhereConfig) || StrUtil.isBlank(knowhereConfig.getApiKey())) {
				return Pair.of(FileParserStatusEnums.PARSE_FAIL, "Knowhere API Key 未配置");
			}

			byte[] fileBytes = inputStream.readAllBytes();
			JSONObject createRequest = buildCreateJobRequest(documentEntity, knowhereConfig);
			String createUrl = normalizeJobApiUrl(knowhereConfig.getBaseUrl());

			try (HttpResponse response = HttpRequest.post(createUrl)
				.header("Authorization", bearerToken(knowhereConfig.getApiKey()))
				.contentType("application/json")
				.timeout(HTTP_TIMEOUT_MS)
				.body(createRequest.toString())
				.execute()) {

				if (response.getStatus() != 200 && response.getStatus() != 202) {
					log.error("Knowhere 创建 Job 失败，状态码: {}, 文件: {}, 响应: {}", response.getStatus(),
							documentEntity.getName(), response.body());
					return Pair.of(FileParserStatusEnums.PARSE_FAIL,
							String.format("Knowhere 创建 Job 失败，状态码: %d", response.getStatus()));
				}

				JSONObject job = JSONUtil.parseObj(response.body());
				String jobId = job.getStr("job_id");
				String uploadUrl = job.getStr("upload_url");
				if (StrUtil.isBlank(jobId) || StrUtil.isBlank(uploadUrl)) {
					String errorMessage = getResponseErrorMessage(job, "Knowhere 创建 Job 响应缺少 job_id 或 upload_url");
					log.error("Knowhere 创建 Job 失败，文件: {}, 错误: {}", documentEntity.getName(), errorMessage);
					return Pair.of(FileParserStatusEnums.PARSE_FAIL, errorMessage);
				}

				uploadFile(uploadUrl, job.getJSONObject("upload_headers"), fileBytes);
				log.info("Knowhere Job 提交成功，文件: {}, jobId: {}", documentEntity.getName(), jobId);
				return Pair.of(FileParserStatusEnums.ASYNC_PARSING, TASK_PREFIX + jobId);
			}
		}
		catch (Exception e) {
			log.error("Knowhere 服务异常，文件: {}, 错误: {}", documentEntity.getName(), e.getMessage(), e);
			return Pair.of(FileParserStatusEnums.PARSE_FAIL, String.format("Knowhere 提交 Job 失败: %s", e.getMessage()));
		}
	}

	@Override
	public int getOrder() {
		return 301;
	}

	public static String normalizeBaseUrl(String baseUrl) {
		String url = StrUtil.removeSuffix(StrUtil.blankToDefault(baseUrl, DEFAULT_BASE_URL).trim(), "/");
		if (url.endsWith(JOB_API_PATH)) {
			return StrUtil.removeSuffix(url, JOB_API_PATH);
		}
		return url;
	}

	public static String normalizeJobApiUrl(String baseUrl) {
		return normalizeBaseUrl(baseUrl) + JOB_API_PATH;
	}

	public static String bearerToken(String apiKey) {
		return String.format("Bearer %s", apiKey);
	}

	private JSONObject buildCreateJobRequest(AiDocumentEntity documentEntity, AiModelEntity knowhereConfig) {
		JSONObject request = new JSONObject();
		request.set("source_type", "file");
		request.set("file_name", documentEntity.getName());
		request.set("data_id", String.valueOf(documentEntity.getId()));
		request.set("parsing_params", buildParsingParams(knowhereConfig));
		return request;
	}

	private JSONObject buildParsingParams(AiModelEntity knowhereConfig) {
		String model = "advanced";
		Boolean ocrEnabled = true;
		if (StrUtil.isNotBlank(knowhereConfig.getExtData())) {
			JSONObject extData = JSONUtil.parseObj(knowhereConfig.getExtData());
			model = StrUtil.blankToDefault(extData.getStr("model"), model);
			ocrEnabled = Objects.requireNonNullElse(extData.getBool("ocr_enabled"),
					Objects.requireNonNullElse(extData.getBool("ocrEnabled"), ocrEnabled));
		}
		JSONObject parsingParams = new JSONObject();
		parsingParams.set("model", model);
		parsingParams.set("ocr_enabled", ocrEnabled);
		return parsingParams;
	}

	private void uploadFile(String uploadUrl, JSONObject uploadHeaders, byte[] fileBytes) {
		HttpRequest uploadRequest = HttpRequest.put(uploadUrl).timeout(HTTP_TIMEOUT_MS);
		if (Objects.nonNull(uploadHeaders)) {
			uploadHeaders.forEach((key, value) -> uploadRequest.header(key, String.valueOf(value)));
		}
		if (Objects.isNull(uploadHeaders) || !uploadHeaders.containsKey("Content-Type")) {
			uploadRequest.contentType("application/octet-stream");
		}

		try (HttpResponse uploadResponse = uploadRequest.body(fileBytes).execute()) {
			if (uploadResponse.getStatus() != 200 && uploadResponse.getStatus() != 204) {
				throw new IllegalStateException(String.format("Knowhere 文件上传失败，状态码: %d", uploadResponse.getStatus()));
			}
		}
	}

	private String getResponseErrorMessage(JSONObject response, String defaultMessage) {
		JSONObject error = response.getJSONObject("error");
		if (Objects.nonNull(error) && StrUtil.isNotBlank(error.getStr("message"))) {
			return error.getStr("message");
		}
		return defaultMessage;
	}

}
