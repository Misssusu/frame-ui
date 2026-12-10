package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.constant.MaterialStatusEnums;
import com.shiwensoft.frame.aigc.dto.AiImageCompletionsDTO;
import com.shiwensoft.frame.aigc.dto.AiVideoCompletionsDTO;
import com.shiwensoft.frame.aigc.dto.AiVideoTaskDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.AiAssistantArkService;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.volcengine.ark.runtime.model.content.generation.CreateContentGenerationTaskRequest;
import com.volcengine.ark.runtime.model.content.generation.CreateContentGenerationTaskResult;
import com.volcengine.ark.runtime.model.content.generation.GetContentGenerationTaskRequest;
import com.volcengine.ark.runtime.model.content.generation.GetContentGenerationTaskResponse;
import com.volcengine.ark.runtime.model.images.generation.GenerateImagesRequest;
import com.volcengine.ark.runtime.model.images.generation.ImagesResponse;
import com.volcengine.ark.runtime.model.images.generation.ResponseFormat;
import com.volcengine.ark.runtime.model.multimodalembeddings.MultimodalEmbedding;
import com.volcengine.ark.runtime.model.multimodalembeddings.MultimodalEmbeddingInput;
import com.volcengine.ark.runtime.model.multimodalembeddings.MultimodalEmbeddingRequest;
import com.volcengine.ark.runtime.model.multimodalembeddings.MultimodalEmbeddingResult;
import com.volcengine.ark.runtime.service.ArkService;
import okhttp3.ConnectionPool;
import okhttp3.Dispatcher;
import org.springframework.util.CollectionUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 火山引擎 ARK 特殊模型服务实现。
 * <p>
 * 负责将业务层图像生成、视频生成和文本/图片嵌入请求转换为 ARK Runtime SDK 调用，
 * 并统一处理响应解析、状态映射和异常转换。
 * </p>
 *
 * @author frame
 * @date 2026/04/19
 */
public class AiAssistantArkServiceImpl implements AiAssistantArkService {

    /**
     * 默认连接池空闲连接存活时长，单位秒。
     */
    private static final long DEFAULT_KEEP_ALIVE_SECONDS = 1L;

    /**
     * SDK 客户端实例。
     */
    private final ArkService arkService;

    /**
     * 基于模型配置构建 ARK 领域服务。
     *
     * @param model ARK 模型配置，包含 API Key、Base URL 和模型名称
     */
    public AiAssistantArkServiceImpl(AiModelEntity model) {
        AiModelEntity config = Objects.requireNonNull(model, "ARK 模型配置不能为空");
        this.arkService = buildArkService(config);
    }

    /**
     * 使用 ARK 图像生成模型生成图片。
     *
     * @param imageCompletionsDTO 图像生成业务参数，包含尺寸、参考图等信息
     * @param prompt              最终用于提交给模型的提示词
     * @param aiModelEntity       当前选中的 ARK 模型配置
     * @return 第三方返回的图片 URL 列表
     */
    @Override
    public List<String> generateImages(AiImageCompletionsDTO imageCompletionsDTO, String prompt,
                                       AiModelEntity aiModelEntity) {
        JSONObject imageExtData = resolveImageExtData(aiModelEntity);
        JSONObject imageDefaults = resolveImageDefaults(imageExtData);
        var builder = GenerateImagesRequest.builder()
                .model(aiModelEntity.getModelName())
                .prompt(prompt)
                .size(resolveImageSize(imageCompletionsDTO, imageExtData))
                .responseFormat(ResponseFormat.Url)
                .stream(Boolean.FALSE)
                .watermark(resolveImageWatermark(imageDefaults))
                .sequentialImageGeneration(resolveSequentialImageGeneration(imageDefaults));

        Integer seed = resolveImageSeed(imageCompletionsDTO);
        if (Objects.nonNull(seed)) {
            builder.seed(seed);
        }

        Double guidanceScale = resolveGuidanceScale(imageCompletionsDTO, imageDefaults);
        if (Objects.nonNull(guidanceScale)) {
            builder.guidanceScale(guidanceScale);
        }

        List<String> referenceImages = resolveReferenceImages(imageCompletionsDTO);
        if (!referenceImages.isEmpty()) {
            builder.image(referenceImages);
        }

        ImagesResponse response = arkService.generateImages(builder.build());
        List<String> imageUrls = extractImageUrls(response);
        if (imageUrls.isEmpty()) {
            throw new CheckedException("ARK 图片生成失败，未返回图像结果");
        }
        return imageUrls;
    }

    /**
     * 提交 ARK 视频生成任务。
     *
     * @param aiModelEntity       当前选中的 ARK 视频模型配置
     * @param videoCompletionsDTO 视频生成业务参数，支持文生视频和图生视频
     * @return 统一的视频任务提交结果
     */
    @Override
    public AiVideoTaskDTO.VideoRequestModelResponse generateVideo(AiModelEntity aiModelEntity,
                                                                            AiVideoCompletionsDTO videoCompletionsDTO) {
        var builder = CreateContentGenerationTaskRequest.builder()
                .model(aiModelEntity.getModelName())
                .content(buildVideoContents(videoCompletionsDTO))
                .watermark(ObjectUtil.defaultIfNull(videoCompletionsDTO.getWatermark(), Boolean.FALSE))
                .duration(resolveDuration(videoCompletionsDTO));

        if (StrUtil.isNotBlank(videoCompletionsDTO.getResolution())) {
            builder.resolution(videoCompletionsDTO.getResolution());
        }
        if (StrUtil.isNotBlank(videoCompletionsDTO.getRatio())) {
            builder.ratio(videoCompletionsDTO.getRatio());
        }
        if (Objects.nonNull(videoCompletionsDTO.getSeed()) && videoCompletionsDTO.getSeed() >= 0) {
            builder.seed(videoCompletionsDTO.getSeed().longValue());
        }

        CreateContentGenerationTaskResult result = arkService.createContentGenerationTask(builder.build());
        if (Objects.isNull(result) || StrUtil.isBlank(result.getId())) {
            throw new CheckedException("ARK 视频生成任务提交失败，未返回 taskId");
        }

        AiVideoTaskDTO.VideoRequestModelResponse response = new AiVideoTaskDTO.VideoRequestModelResponse();
        response.setRequestId(result.getId());
        return response;
    }

    /**
     * 查询 ARK 视频任务状态。
     *
     * @param aiModelEntity 当前选中的 ARK 视频模型配置
     * @param taskId        视频任务 ID
     * @return 统一的视频任务状态结果
     */
    @Override
    public AiVideoTaskDTO.VideoGetModelResponse getVideo(AiModelEntity aiModelEntity, String taskId) {
        GetContentGenerationTaskRequest request = GetContentGenerationTaskRequest.builder().taskId(taskId).build();
        GetContentGenerationTaskResponse response = arkService.getContentGenerationTask(request);
        AiVideoTaskDTO.VideoGetModelResponse result = new AiVideoTaskDTO.VideoGetModelResponse();
        result.setStatus(mapArkVideoStatus(Objects.nonNull(response) ? response.getStatus() : null));
        result.setReason(extractVideoFailureReason(response));

        AiVideoTaskDTO.VideoGetModelResult data = new AiVideoTaskDTO.VideoGetModelResult();
        String videoUrl = extractVideoUrl(response);
        if (StrUtil.isNotBlank(videoUrl)) {
            AiVideoTaskDTO.Video video = new AiVideoTaskDTO.Video();
            video.setUrl(videoUrl);
            video.setThumbnailUrl(extractLastFrameUrl(response));
            data.setVideos(List.of(video));
        }
        result.setResults(data);
        return result;
    }

    /**
     * 对文本执行 ARK 多模态嵌入。
     *
     * @param aiModelEntity 当前选中的 ARK 嵌入模型配置
     * @param text          待向量化的文本内容
     * @return 文本对应的向量结果
     */
    @Override
    public List<Float> embedText(AiModelEntity aiModelEntity, String text) {
        MultimodalEmbeddingInput input = MultimodalEmbeddingInput.builder().type("text").text(text).build();
        return doEmbedding(aiModelEntity, List.of(input));
    }

    /**
     * 对图片执行 ARK 多模态嵌入。
     *
     * @param aiModelEntity  当前选中的 ARK 嵌入模型配置
     * @param imageUrlOrData 图片 URL、Data URL 或 Base64 数据
     * @return 图片对应的向量结果
     */
    @Override
    public List<Float> embedImage(AiModelEntity aiModelEntity, String imageUrlOrData) {
        MultimodalEmbeddingInput input = MultimodalEmbeddingInput.builder()
                .type("image_url")
                .imageUrl(new MultimodalEmbeddingInput.MultiModalEmbeddingContentPartImageURL(imageUrlOrData))
                .build();
        return doEmbedding(aiModelEntity, List.of(input));
    }

    /**
     * 构建 SDK 客户端。
     *
     * @param model ARK 模型配置
     * @return 可复用的 SDK 客户端实例
     */
    private ArkService buildArkService(AiModelEntity model) {
        ConnectionPool connectionPool = new ConnectionPool(5, DEFAULT_KEEP_ALIVE_SECONDS, TimeUnit.SECONDS);
        Dispatcher dispatcher = new Dispatcher();
        ArkService.Builder builder = ArkService.builder()
                .apiKey(model.getApiKey())
                .connectionPool(connectionPool)
                .dispatcher(dispatcher)
                .connectTimeout(Duration.ofSeconds(30))
                .callTimeout(Duration.ofMinutes(3));
        if (StrUtil.isNotBlank(model.getBaseUrl())) {
            builder.baseUrl(model.getBaseUrl());
        }
        return builder.build();
    }

    /**
     * 执行多模态嵌入请求并提取向量结果。
     *
     * @param aiModelEntity 当前选中的 ARK 嵌入模型配置
     * @param inputs        已组装好的输入项列表
     * @return Float 类型的向量列表
     */
    private List<Float> doEmbedding(AiModelEntity aiModelEntity, List<MultimodalEmbeddingInput> inputs) {
        MultimodalEmbeddingRequest request = MultimodalEmbeddingRequest.builder()
                .model(aiModelEntity.getModelName())
                .input(inputs)
                .build();
        MultimodalEmbeddingResult result = arkService.createMultiModalEmbeddings(request);
        MultimodalEmbedding embedding = Objects.nonNull(result) ? result.getData() : null;
        if (Objects.isNull(embedding) || CollectionUtils.isEmpty(embedding.getEmbedding())) {
            throw new CheckedException("ARK 多模态嵌入失败，未返回向量结果");
        }
        return embedding.getEmbedding().stream().map(Double::floatValue).collect(Collectors.toList());
    }

    /**
     * 构建视频生成内容列表。
     *
     * @param videoCompletionsDTO 视频生成业务参数
     * @return SDK 所需的内容项列表
     */
    private List<CreateContentGenerationTaskRequest.Content> buildVideoContents(AiVideoCompletionsDTO videoCompletionsDTO) {
        List<CreateContentGenerationTaskRequest.Content> contents = new ArrayList<>();
        contents.add(CreateContentGenerationTaskRequest.Content.builder()
                .type("text")
                .text(buildVideoPrompt(videoCompletionsDTO))
                .build());
        if (StrUtil.isNotBlank(videoCompletionsDTO.getImage())) {
            contents.add(CreateContentGenerationTaskRequest.Content.builder()
                    .type("image_url")
                    .imageUrl(CreateContentGenerationTaskRequest.ImageUrl.builder().url(videoCompletionsDTO.getImage()).build())
                    .build());
        }
        return contents;
    }

    /**
     * 组装视频生成的最终提示词。
     *
     * @param videoCompletionsDTO 视频生成业务参数
     * @return 可直接提交给视频模型的文本提示词
     */
    private String buildVideoPrompt(AiVideoCompletionsDTO videoCompletionsDTO) {
        if (StrUtil.isBlank(videoCompletionsDTO.getNegativePrompt())) {
            return videoCompletionsDTO.getPrompt();
        }
        return videoCompletionsDTO.getPrompt() + "\n负向提示词：" + videoCompletionsDTO.getNegativePrompt();
    }

    /**
     * 解析图片尺寸，未传值时回退到默认正方形尺寸。
     *
     * @param imageCompletionsDTO 图像生成业务参数
     * @return 可直接传入 SDK 的尺寸字符串
     */
    private JSONObject resolveImageExtData(AiModelEntity aiModelEntity) {
        if (Objects.isNull(aiModelEntity) || StrUtil.isBlank(aiModelEntity.getExtData())
                || !JSONUtil.isTypeJSON(aiModelEntity.getExtData())) {
            return new JSONObject();
        }
        JSONObject ext = JSONUtil.parseObj(aiModelEntity.getExtData());
        JSONObject image = ext.getJSONObject("image");
        return Objects.nonNull(image) ? image : new JSONObject();
    }

    private JSONObject resolveImageDefaults(JSONObject imageExtData) {
        JSONObject defaults = imageExtData.getJSONObject("defaults");
        return Objects.nonNull(defaults) ? defaults : new JSONObject();
    }

    private String resolveImageSize(AiImageCompletionsDTO imageCompletionsDTO, JSONObject imageExtData) {
        if (StrUtil.isNotBlank(imageCompletionsDTO.getImageSize())) {
            return imageCompletionsDTO.getImageSize();
        }
        String defaultSize = imageExtData.getStr("defaultSize");
        return StrUtil.blankToDefault(defaultSize, null);
    }

    /**
     * 解析图像生成随机种子。
     *
     * @param imageCompletionsDTO 图像生成业务参数
     * @return Integer 范围内的种子值，未设置时返回 null
     */
    private Integer resolveImageSeed(AiImageCompletionsDTO imageCompletionsDTO) {
        if (imageCompletionsDTO.getSeed() <= 0 || imageCompletionsDTO.getSeed() > Integer.MAX_VALUE) {
            return null;
        }
        return (int) imageCompletionsDTO.getSeed();
    }

    /**
     * 解析引导系数。
     *
     * @param imageCompletionsDTO 图像生成业务参数
     * @return 合法的引导系数，未设置时返回 null
     */
    private Double resolveGuidanceScale(AiImageCompletionsDTO imageCompletionsDTO, JSONObject imageDefaults) {
        if (imageCompletionsDTO.getGuidanceScale() > 0) {
            return imageCompletionsDTO.getGuidanceScale();
        }
        Double extGuidanceScale = imageDefaults.getDouble("guidanceScale");
        return Objects.nonNull(extGuidanceScale) && extGuidanceScale > 0 ? extGuidanceScale : null;
    }

    private Boolean resolveImageWatermark(JSONObject imageDefaults) {
        Boolean watermark = imageDefaults.getBool("watermark");
        return Objects.nonNull(watermark) ? watermark : Boolean.FALSE;
    }

    private String resolveSequentialImageGeneration(JSONObject imageDefaults) {
        return StrUtil.blankToDefault(imageDefaults.getStr("sequentialImageGeneration"), "disabled");
    }

    /**
     * 解析视频时长。
     *
     * @param videoCompletionsDTO 视频生成业务参数
     * @return SDK 所需的秒级时长
     */
    private Long resolveDuration(AiVideoCompletionsDTO videoCompletionsDTO) {
        return Long.valueOf(ObjectUtil.defaultIfNull(videoCompletionsDTO.getDuration(), 5));
    }

    /**
     * 从图像生成响应中提取 URL。
     *
     * @param response SDK 图像生成响应
     * @return 结果 URL 列表
     */
    private List<String> extractImageUrls(ImagesResponse response) {
        if (Objects.isNull(response) || CollectionUtils.isEmpty(response.getData())) {
            return Collections.emptyList();
        }
        return response.getData().stream()
                .map(ImagesResponse.Image::getUrl)
                .filter(StrUtil::isNotBlank)
                .toList();
    }

    /**
     * 从视频任务响应中提取视频 URL。
     *
     * @param response SDK 视频任务状态响应
     * @return 可访问的视频 URL，若无结果则返回空字符串
     */
    private String extractVideoUrl(GetContentGenerationTaskResponse response) {
        if (Objects.isNull(response) || Objects.isNull(response.getContent())) {
            return StrUtil.EMPTY;
        }
        return StrUtil.blankToDefault(response.getContent().getVideoUrl(), response.getContent().getFileUrl());
    }

    /**
     * 从视频任务响应中提取尾帧地址。
     *
     * @param response SDK 视频任务状态响应
     * @return 尾帧图片 URL，若无则返回空字符串
     */
    private String extractLastFrameUrl(GetContentGenerationTaskResponse response) {
        if (Objects.isNull(response) || Objects.isNull(response.getContent())) {
            return StrUtil.EMPTY;
        }
        return StrUtil.blankToDefault(response.getContent().getLastFrameUrl(), StrUtil.EMPTY);
    }

    /**
     * 提取任务失败原因。
     *
     * @param response SDK 视频任务状态响应
     * @return 用户可读的失败信息
     */
    private String extractVideoFailureReason(GetContentGenerationTaskResponse response) {
        if (Objects.isNull(response) || Objects.isNull(response.getError())) {
            return null;
        }
        String code = StrUtil.blankToDefault(response.getError().getCode(), "UNKNOWN");
        String message = StrUtil.blankToDefault(response.getError().getMessage(), "ARK 视频任务失败");
        return code + ": " + message;
    }

    /**
     * 统一归一图像参考输入。
     * <p>
     * 优先读取多图字段中的首张图，其次回退到单图字段，避免业务层直接处理 SDK 的多图参数细节。
     * </p>
     *
     * @param imageCompletionsDTO 图像生成业务参数
     * @return 传递给 SDK 的参考图列表，最多返回一张
     */
    static List<String> resolveReferenceImages(AiImageCompletionsDTO imageCompletionsDTO) {
        if (Objects.nonNull(imageCompletionsDTO.getImages())) {
            for (String image : imageCompletionsDTO.getImages()) {
                if (StrUtil.isNotBlank(image)) {
                    return List.of(image);
                }
            }
        }
        if (StrUtil.isNotBlank(imageCompletionsDTO.getImage())) {
            return List.of(imageCompletionsDTO.getImage());
        }
        return Collections.emptyList();
    }

    /**
     * 将 ARK 视频状态映射为系统内部素材状态。
     *
     * @param status ARK 原始任务状态
     * @return 系统内部使用的素材状态字符串
     */
    static String mapArkVideoStatus(String status) {
        if (StrUtil.equalsAnyIgnoreCase(status, "queued", "pending")) {
            return MaterialStatusEnums.IN_QUEUE.getStatus();
        }
        if (StrUtil.equalsIgnoreCase(status, "succeeded")) {
            return MaterialStatusEnums.SUCCEED.getStatus();
        }
        if (StrUtil.equalsAnyIgnoreCase(status, "failed", "canceled")) {
            return MaterialStatusEnums.FAILED.getStatus();
        }
        return MaterialStatusEnums.IN_PROGRESS.getStatus();
    }

}
