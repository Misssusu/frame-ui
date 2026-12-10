package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.support.systemone.DecisionRoutingService;
import cn.hutool.core.codec.Base64;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.admin.api.utils.ByteArrayMultipartFile;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.MaterialStatusEnums;
import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.constant.VoiceTypeEnums;
import com.shiwensoft.frame.aigc.dto.*;
import com.shiwensoft.frame.aigc.entity.AiMaterialLogEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.mapper.AiMaterialLogMapper;
import com.shiwensoft.frame.aigc.service.*;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.JSONRepairUtil;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.core.util.R;
import dev.langchain4j.data.image.Image;
import dev.langchain4j.data.message.*;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiImageModel;
import dev.langchain4j.model.output.Response;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.*;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.*;
import static dev.langchain4j.data.message.ImageContent.DetailLevel.AUTO;

/**
 * AI多模态补全服务实现类
 * <p>
 * 提供文本、图像、音频、视频等多模态内容生成服务 支持多种AI模型和供应商集成 实现流式响应和资源管理功能
 *
 * @author frame
 * @date 2025/05/07
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiCompletionsServiceImpl implements AiCompletionsService {

    /**
     * ARK（火山方舟）供应商标识，图片与视频生成共用该 provider。
     */
    private static final String ARK_PROVIDER = "Ark";

    /**
     * 阿里百炼供应商标识。
     */
    private static final String ALIYUN_PROVIDER = "Aliyun";

    /**
     * OpenAI 兼容供应商标识。
     */
    private static final String OPENAI_PROVIDER = "OpenAI";

    /**
     * 远程文件服务 用于保存生成的媒体资源
     */
    private final RemoteFileService remoteFileService;

    /**
     * 模型提供者 管理各种AI模型实例
     */
    private final ModelProvider modelProvider;

    /** 默认 TypeSafe 安全分析路由。 */
    private final DecisionRoutingService decisionRoutingService;

    /**
     * AI知识库配置
     */
    private final AiKnowledgeProperties knowledgeProperties;

    /**
     * DashScope 特殊模型服务
     */
    private final AiDashscopeAssistantService aiDashscopeAssistantService;

    /**
     * 火山引擎实时语音服务
     */
    private final VolcengineRealtimeVoiceService volcengineRealtimeVoiceService;

    private final DeepSeekVoiceService deepSeekVoiceService;

    /**
     * 素材日志数据访问层 记录生成的媒体资源信息
     */
    private final AiMaterialLogMapper materialLogMapper;

    /**
     * 文本内容补全
     * <p>
     * 从消息列表中提取用户消息并生成补全内容 使用默认聊天模型进行流式响应
     *
     * @param aiEditorCompletionsDTOList 包含角色和内容的消息列表
     * @return 流式响应的AI生成结果
     */
    @Override
    public Flux<AiMessageResultDTO> textCompletions(List<AiEditorCompletionsDTO> aiEditorCompletionsDTOList) {
        AiModelEntity aiModel = modelProvider.resolveRuntimeModel(null, ModelTypeEnums.CHAT);

        if (Objects.isNull(aiModel)) {
            return Flux.just(new AiMessageResultDTO("请先设置默认聊天模型"));
        }

        // 提取用户角色的消息，用于生成补全内容
        List<AiEditorCompletionsDTO> userMessages = aiEditorCompletionsDTOList.stream()
                .filter(message -> StrUtil.equalsAnyIgnoreCase(ChatMessageType.USER.name(), message.getRole()))
                .toList();

        List<ChatMessage> chatMessageList = new ArrayList<>();
        if (!userMessages.isEmpty()) {
            chatMessageList.add(UserMessage.from(userMessages.get(0).getContent())); // 第一个用户消息
            if (userMessages.size() > 1) {
                chatMessageList.add(UserMessage.from(userMessages.get(userMessages.size() - 1).getContent())); // 最后一个用户消息
            }
        }

        Pair<StreamingChatModel, AiNoMemoryStreamAssistantService> aiStreamAssistantServicePair = modelProvider
                .getAiNoMemoryStreamAssistant(aiModel.getName());
        return Flux.<String>create(emitter -> {
            aiStreamAssistantServicePair.getKey().chat(chatMessageList, new StreamingChatResponseHandler() {
                @Override
                public void onPartialResponse(String partialResponse) {
                    emitter.next(partialResponse);
                }

                @Override
                public void onCompleteResponse(ChatResponse completeResponse) {
                    emitter.complete();
                }

                @Override
                public void onError(Throwable error) {
                    emitter.error(error);
                }
            });
        }).map(AiMessageResultDTO::new);
    }

    /**
     * AI图像生成
     * <p>
     * 根据运行时模型供应商生成或编辑图像，自动下载并保存生成的图像资源。
     *
     * @param imageCompletionsDTO 包含提示词和模型配置的请求参数
     * @return 生成的图像URL列表
     */
    @Override
    public R<List<String>> imageCompletions(AiImageCompletionsDTO imageCompletionsDTO) {

        AiModelEntity aiModelEntity = modelProvider.resolveRuntimeModel(imageCompletionsDTO.getModel(), ModelTypeEnums.IMAGE);

        if (aiModelEntity == null) {
            return R.failed("图片模型不存在");
        }

        if (isArkModel(aiModelEntity)) {
            return arkImage(imageCompletionsDTO, aiModelEntity);
        }

        if (isAliyunModel(aiModelEntity)) {
            return aliyunImage(imageCompletionsDTO, aiModelEntity);
        }

        if (isOpenAiModel(aiModelEntity)) {
            return openAiImage(imageCompletionsDTO, aiModelEntity);
        }

        return R.failed("不支持当前图片模型供应商");
    }

    private R<List<String>> arkImage(AiImageCompletionsDTO imageCompletionsDTO, AiModelEntity aiModelEntity) {
        AiAssistantArkService arkAssistant = modelProvider.getArkAssistant(aiModelEntity);
        if (Objects.isNull(arkAssistant)) {
            return R.failed("ARK 模型配置不存在");
        }

        String resultPrompt = buildImagePrompt(imageCompletionsDTO);
        return R.ok(arkAssistant.generateImages(imageCompletionsDTO, resultPrompt, aiModelEntity).stream()
                .map(imageUrl -> saveRemoteMedia(imageUrl, null, ".png", ModelTypeEnums.IMAGE.getType(),
                        imageCompletionsDTO.getPrompt(), imageCompletionsDTO.getModel()))
                .toList());
    }

    private R<List<String>> aliyunImage(AiImageCompletionsDTO imageCompletionsDTO, AiModelEntity aiModelEntity) {
        return R.ok(aiDashscopeAssistantService.generateImages(imageCompletionsDTO, aiModelEntity).stream()
                .map(imageUrl -> saveRemoteMedia(imageUrl, null, ".png", ModelTypeEnums.IMAGE.getType(),
                        imageCompletionsDTO.getPrompt(), imageCompletionsDTO.getModel()))
                .toList());
    }

    private R<List<String>> openAiImage(AiImageCompletionsDTO imageCompletionsDTO, AiModelEntity aiModelEntity) {
        if (StrUtil.hasBlank(aiModelEntity.getApiKey(), aiModelEntity.getBaseUrl(), aiModelEntity.getModelName())) {
            return R.failed("OpenAI 图片模型配置不完整");
        }

        try {
            List<String> referenceImages = collectReferenceImages(imageCompletionsDTO);
            byte[] imageBytes = referenceImages.isEmpty()
                    ? openAiGenerateImage(imageCompletionsDTO, aiModelEntity)
                    : openAiEditImage(imageCompletionsDTO, aiModelEntity, referenceImages.get(0));
            String localURL = saveRemoteMedia(null, imageBytes, ".png", ModelTypeEnums.IMAGE.getType(),
                    imageCompletionsDTO.getPrompt(), imageCompletionsDTO.getModel());
            return R.ok(List.of(localURL));
        } catch (Exception exception) {
            log.error("OpenAI 图片生成失败", exception);
            return R.failed("OpenAI 图片生成失败：" + exception.getMessage());
        }
    }

    private byte[] openAiGenerateImage(AiImageCompletionsDTO imageCompletionsDTO, AiModelEntity aiModelEntity) {
        OpenAiImageModel imageModel = OpenAiImageModel.builder()
                .apiKey(aiModelEntity.getApiKey())
                .baseUrl(aiModelEntity.getBaseUrl())
                .modelName(aiModelEntity.getModelName())
                .size(resolveOpenAiImageSize(imageCompletionsDTO))
                .timeout(Duration.ofSeconds(knowledgeProperties.getConnectTimeout()))
                .build();
        Response<Image> response = imageModel.generate(imageCompletionsDTO.getPrompt());
        return decodeOpenAiImageBytes(openAiImageBase64(response.content(),
                Math.toIntExact(Duration.ofSeconds(knowledgeProperties.getConnectTimeout()).toMillis())));
    }

    private byte[] openAiEditImage(AiImageCompletionsDTO imageCompletionsDTO, AiModelEntity aiModelEntity,
                                   String referenceImage) {
        String responseBody = HttpRequest.post(openAiImageEndpoint(aiModelEntity, "/images/edits"))
                .header("Authorization", "Bearer " + aiModelEntity.getApiKey())
                .form("model", aiModelEntity.getModelName())
                .form("prompt", imageCompletionsDTO.getPrompt())
                .form("size", resolveOpenAiImageSize(imageCompletionsDTO))
                .form("image[]", decodeOpenAiImageBytes(referenceImage), "reference.png")
                .execute()
                .body();
        return decodeOpenAiImageBytes(openAiImageBase64(responseBody));
    }

    /**
     * AI视频生成
     * <p>
     * 使用AI模型生成视频内容 支持异步生成，返回任务ID供后续查询 记录生成任务状态到素材日志表
     *
     * @param aiVideoCompletionsDTO 包含提示词和模型配置的视频生成请求
     * @return 视频生成任务ID
     */
    @Override
    public R videoCompletions(AiVideoCompletionsDTO aiVideoCompletionsDTO) {

        AiModelEntity aiModelEntity = modelProvider.resolveRuntimeModel(aiVideoCompletionsDTO.getModel(), ModelTypeEnums.VIDEO);

        if (aiModelEntity == null) {
            return R.failed("视频模型不存在");
        }

        if (!isArkModel(aiModelEntity)) {
            return R.failed("仅支持 ARK 视频生成模型");
        }

        ChatModel chatModel = modelProvider.getAiAssistant().getKey();
        String resultPrompt = chatModel
                .chat(PromptBuilder.render(GEN_IMAGE, Map.of("input", aiVideoCompletionsDTO.getPrompt())));

        AiAssistantArkService arkAssistant = modelProvider.getArkAssistant(aiModelEntity);
        if (Objects.isNull(arkAssistant)) {
            return R.failed("ARK 模型配置不存在");
        }

        aiVideoCompletionsDTO.setModel(aiModelEntity.getModelName());
        aiVideoCompletionsDTO.setPrompt(resultPrompt);
        AiVideoTaskDTO.VideoRequestModelResponse videoRequestModelResponse = arkAssistant
                .generateVideo(aiModelEntity, aiVideoCompletionsDTO);
        AiMaterialLogEntity logEntity = new AiMaterialLogEntity();
        logEntity.setMaterialType(ModelTypeEnums.VIDEO.getType());
        logEntity.setOriginalUrl(videoRequestModelResponse.getRequestId());
        logEntity.setPrompt(resultPrompt);
        logEntity.setMaterialStatus(MaterialStatusEnums.IN_PROGRESS.getStatus());
        logEntity.setModelName(aiModelEntity.getName());
        materialLogMapper.insert(logEntity);
        return R.ok(videoRequestModelResponse.getRequestId());
    }

    private String buildImagePrompt(AiImageCompletionsDTO imageCompletionsDTO) {
        String limitPrompt = PromptBuilder.render(GEN_IMAGE_LIMIT,
                Map.of(AiImageCompletionsDTO.Fields.imageSize,
                        Objects.requireNonNullElse(imageCompletionsDTO.getImageSize(), "1024x1024"),
                        AiImageCompletionsDTO.Fields.negativePrompt,
                        Objects.requireNonNullElse(imageCompletionsDTO.getNegativePrompt(), StrUtil.EMPTY)));
        if (hasReferenceImages(imageCompletionsDTO)) {
            return imageCompletionsDTO.getPrompt() + limitPrompt;
        }

        ChatModel chatModel = modelProvider.getAiAssistant().getKey();
        return chatModel.chat(PromptBuilder.render(GEN_IMAGE, Map.of("input", imageCompletionsDTO.getPrompt())))
                + limitPrompt;
    }

    private boolean hasReferenceImages(AiImageCompletionsDTO imageCompletionsDTO) {
        return !collectReferenceImages(imageCompletionsDTO).isEmpty();
    }

    private boolean isArkModel(AiModelEntity aiModelEntity) {
        return Objects.nonNull(aiModelEntity)
                && StrUtil.equals(aiModelEntity.getProvider(), ARK_PROVIDER);
    }

    private boolean isAliyunModel(AiModelEntity aiModelEntity) {
        return Objects.nonNull(aiModelEntity)
                && StrUtil.equals(aiModelEntity.getProvider(), ALIYUN_PROVIDER);
    }

    private boolean isOpenAiModel(AiModelEntity aiModelEntity) {
        return Objects.nonNull(aiModelEntity)
                && StrUtil.equals(aiModelEntity.getProvider(), OPENAI_PROVIDER);
    }

    /**
     * 读取 LangChain4j OpenAI 图片模型返回的图片内容。
     * <p>
     * 优先返回 {@code base64Data} 纯 base64；仅有 {@code url} 时按 {@code timeoutMs} 下载后编码为纯 base64，不含 data URI。
     *
     * @param image     OpenAI 图片响应，须包含非空 {@code base64Data} 或 {@code url}
     * @param timeoutMs 下载 {@code url} 的超时毫秒数，须与模型连接超时一致
     * @return 纯 base64 图片内容
     * @throws CheckedException 响应为空、无图片数据、下载失败、非 2xx 或响应体为空时抛出
     */
    static String openAiImageBase64(Image image, int timeoutMs) {
        if (Objects.isNull(image)) {
            throw new CheckedException("OpenAI 图片生成失败，未返回图像结果");
        }

        if (StrUtil.isNotBlank(image.base64Data())) {
            return image.base64Data();
        }

        if (Objects.nonNull(image.url())) {
            try (HttpResponse response = HttpRequest.get(image.url().toString()).timeout(timeoutMs).execute()) {
                if (!response.isOk()) {
                    throw new CheckedException("OpenAI 图片生成失败，未返回图像结果");
                }
                byte[] bytes = response.bodyBytes();
                if (ArrayUtil.isEmpty(bytes)) {
                    throw new CheckedException("OpenAI 图片生成失败，未返回图像结果");
                }
                return Base64.encode(bytes);
            } catch (CheckedException exception) {
                throw exception;
            } catch (Exception exception) {
                throw new CheckedException("OpenAI 图片生成失败，未返回图像结果", exception);
            }
        }

        throw new CheckedException("OpenAI 图片生成失败，未返回图像结果");
    }

    /**
     * 读取 OpenAI 图片 edit 接口返回的首张 base64 图片数据。
     *
     * @param responseBody OpenAI 图片接口 JSON 响应体
     * @return base64 编码后的图片内容
     * @throws CheckedException 响应为空、非 JSON 或未包含图片结果时抛出
     */
    static String openAiImageBase64(String responseBody) {
        if (StrUtil.isBlank(responseBody) || !JSONUtil.isTypeJSON(responseBody)) {
            throw new CheckedException("OpenAI 图片生成失败，未返回图像结果");
        }

        JSONArray data = JSONUtil.parseObj(responseBody).getJSONArray("data");
        if (data == null || data.isEmpty()) {
            throw new CheckedException("OpenAI 图片生成失败，未返回图像结果");
        }

        JSONObject firstImage = data.getJSONObject(0);
        String base64 = firstImage == null ? null : firstImage.getStr("b64_json");
        if (StrUtil.isBlank(base64)) {
            throw new CheckedException("OpenAI 图片生成失败，未返回图像结果");
        }
        return base64;
    }

    /**
     * 解码 OpenAI 图片 base64 内容，兼容前端上传的 data URL。
     *
     * @param base64OrDataUrl 纯 base64 字符串或 data URL
     * @return 图片字节数组
     * @throws CheckedException 输入为空或 base64 非法时抛出
     */
    static byte[] decodeOpenAiImageBytes(String base64OrDataUrl) {
        if (StrUtil.isBlank(base64OrDataUrl)) {
            throw new CheckedException("OpenAI 参考图为空");
        }

        String base64 = base64OrDataUrl;
        int commaIndex = base64OrDataUrl.indexOf(StrUtil.COMMA);
        if (base64OrDataUrl.startsWith("data:") && commaIndex >= 0) {
            base64 = base64OrDataUrl.substring(commaIndex + 1);
        }

        try {
            return Base64.decode(base64);
        } catch (IllegalArgumentException exception) {
            throw new CheckedException("OpenAI 图片数据不是有效的 base64");
        }
    }

    /**
     * 解析 OpenAI 图片尺寸，未传时默认使用 1024x1024。
     *
     * @param imageCompletionsDTO 图片生成请求参数
     * @return OpenAI 图片接口尺寸参数
     */
    static String resolveOpenAiImageSize(AiImageCompletionsDTO imageCompletionsDTO) {
        return StrUtil.blankToDefault(imageCompletionsDTO.getImageSize(), "1024x1024");
    }

    /**
     * 拼接 OpenAI 兼容图片接口地址。
     *
     * @param aiModelEntity OpenAI 兼容模型配置，baseUrl 允许带或不带结尾斜杠
     * @param path          图片接口路径
     * @return 完整接口地址
     */
    private String openAiImageEndpoint(AiModelEntity aiModelEntity, String path) {
        return StrUtil.removeSuffix(aiModelEntity.getBaseUrl(), StrUtil.SLASH) + path;
    }

    private List<String> collectReferenceImages(AiImageCompletionsDTO imageCompletionsDTO) {
        if (imageCompletionsDTO.getImages() != null && !imageCompletionsDTO.getImages().isEmpty()) {
            return imageCompletionsDTO.getImages().stream()
                    .filter(StrUtil::isNotBlank)
                    .toList();
        }

        if (StrUtil.isNotBlank(imageCompletionsDTO.getImage())) {
            return List.of(imageCompletionsDTO.getImage());
        }

        return Collections.emptyList();
    }

    /**
     * 查询视频生成状态
     * <p>
     * 根据任务ID查询视频生成进度 生成完成后自动下载视频文件 更新素材日志记录状态
     *
     * @param taskId    视频生成任务ID
     * @param modelName 使用的模型名称
     * @return 视频生成状态和结果
     */
    @Override
    public R videoStatus(String taskId, String modelName) {
        AiModelEntity aiModelEntity = modelProvider.resolveRuntimeModel(modelName, ModelTypeEnums.VIDEO);
        if (aiModelEntity == null) {
            return R.failed("视频模型不存在");
        }

        if (!isArkModel(aiModelEntity)) {
            return R.failed("仅支持 ARK 视频生成模型");
        }

        AiAssistantArkService arkAssistant = modelProvider.getArkAssistant(aiModelEntity);
        if (Objects.isNull(arkAssistant)) {
            return R.failed("ARK 模型配置不存在");
        }

        AiVideoTaskDTO.VideoGetModelResponse modelResponse = arkAssistant.getVideo(aiModelEntity, taskId);

        AiMaterialLogEntity aiMaterialLog = new AiMaterialLogEntity();
        if (StrUtil.equalsAnyIgnoreCase(MaterialStatusEnums.SUCCEED.getStatus(), modelResponse.getStatus())
                && Objects.nonNull(modelResponse.getResults())
                && Objects.nonNull(modelResponse.getResults().getVideos())) {
            // 视频生成成功，下载到本地
            for (AiVideoTaskDTO.Video video : modelResponse.getResults().getVideos()) {
                // 下载视频文件并获取本地URL
                String localURL = saveRemoteMedia(video.getUrl(), null, ".mp4", null, null, null);
                video.setUrl(localURL);
                // 更新本地URL到日志记录
                aiMaterialLog.setLocalUrl(localURL);
            }
        }
        aiMaterialLog.setMaterialStatus(modelResponse.getStatus());
        materialLogMapper.update(aiMaterialLog,
                Wrappers.<AiMaterialLogEntity>lambdaQuery().eq(AiMaterialLogEntity::getOriginalUrl, taskId));
        log.info("视频状态查询，任务ID：{}，结果 {}", taskId, modelResponse);
        return R.ok(modelResponse);
    }

    /**
     * 文本转语音
     * <p>
     * 将文本内容转换为语音文件 支持多种语音模型和音色选择 生成的音频文件自动保存到本地
     *
     * @param aiVoiceCompletionsDTO 包含文本内容、模型和音色配置的请求
     * @return 生成的音频文件URL
     */
    @Override
    @SneakyThrows
    public R voiceCompletions(AiVoiceCompletionsDTO aiVoiceCompletionsDTO) {
        AiModelEntity aiModelEntity = modelProvider.resolveRuntimeVoiceModel(aiVoiceCompletionsDTO.getModel(), VoiceTypeEnums.TEXT_TO_SPEECH);

        if (aiModelEntity == null) {
            return R.failed("模型不存在");
        }

        if (StrUtil.equals(aiModelEntity.getProvider(), "DeepSeek")) {
            byte[] audio = deepSeekVoiceService.synthesize(aiModelEntity, aiVoiceCompletionsDTO);
            return R.ok(saveRemoteMedia(null, audio, ".wav", ModelTypeEnums.VOICE.getType(),
                    aiVoiceCompletionsDTO.getInput(), aiModelEntity.getModelName()));
        }

        if (isDashscopeQwenTtsModel(aiModelEntity)) {
            return dashscopeVoice(aiVoiceCompletionsDTO, aiModelEntity);
        }

        if (isVolcengineTtsModel(aiModelEntity)) {
            return volcengineVoice(aiVoiceCompletionsDTO, aiModelEntity);
        }

        if (!isSiliconflowVoiceModel(aiModelEntity)) {
            return R.failed("暂不支持当前语音模型供应商");
        }

        AiAssistantSiliconflowService fileAssistant = modelProvider
                .getSiliconflowAssistant(aiModelEntity.getName());
        aiVoiceCompletionsDTO
                .setVoice(StrUtil.format("{}:{}", aiModelEntity.getModelName(), aiVoiceCompletionsDTO.getVoice()));
        aiVoiceCompletionsDTO.setModel(aiModelEntity.getModelName());
        Resource resource = fileAssistant.textToAudio(aiVoiceCompletionsDTO);

        String localURL = saveRemoteMedia(null, resource.getContentAsByteArray(), ".mp3",
                ModelTypeEnums.VOICE.getType(), aiVoiceCompletionsDTO.getInput(), aiVoiceCompletionsDTO.getModel());
        return R.ok(localURL);
    }

    private R<String> volcengineVoice(AiVoiceCompletionsDTO aiVoiceCompletionsDTO, AiModelEntity aiModelEntity) {
        byte[] audioBytes = volcengineRealtimeVoiceService.textToAudio(aiModelEntity, aiVoiceCompletionsDTO);
        String localURL = saveRemoteMedia(null, audioBytes, ".wav",
                ModelTypeEnums.VOICE.getType(), aiVoiceCompletionsDTO.getInput(), aiModelEntity.getModelName());
        return R.ok(localURL);
    }

    private R<String> dashscopeVoice(AiVoiceCompletionsDTO aiVoiceCompletionsDTO, AiModelEntity aiModelEntity) {
        byte[] audioBytes = aiDashscopeAssistantService.textToAudio(aiModelEntity, aiVoiceCompletionsDTO);
        String localURL = saveRemoteMedia(null, audioBytes, ".wav",
                ModelTypeEnums.VOICE.getType(), aiVoiceCompletionsDTO.getInput(), aiModelEntity.getModelName());
        return R.ok(localURL);
    }

    private boolean isDashscopeQwenTtsModel(AiModelEntity aiModelEntity) {
        return StrUtil.equals(aiModelEntity.getProvider(), ModelSupportEnums.ALIYUN_COSYVOICE_V1.getProvider())
                && isTextToSpeechModel(aiModelEntity);
    }

    private boolean isVolcengineTtsModel(AiModelEntity aiModelEntity) {
        return StrUtil.equals(aiModelEntity.getProvider(), ModelSupportEnums.ARK_DOUBAO_TTS_2_0.getProvider())
                && isTextToSpeechModel(aiModelEntity);
    }

    private boolean isSiliconflowVoiceModel(AiModelEntity aiModelEntity) {
        return StrUtil.equals(aiModelEntity.getProvider(), ModelSupportEnums.SILICONFLOW_SENSE_VOICE_SMALL.getProvider());
    }

    private boolean isTextToSpeechModel(AiModelEntity aiModelEntity) {
        if (StrUtil.isBlank(aiModelEntity.getExtData()) || !JSONUtil.isTypeJSON(aiModelEntity.getExtData())) {
            return true;
        }
        return JSONUtil.parseObj(aiModelEntity.getExtData()).getInt("voiceType", VoiceTypeEnums.TEXT_TO_SPEECH.getType())
                == VoiceTypeEnums.TEXT_TO_SPEECH.getType();
    }

    /**
     * 视觉分析
     *
     * @param imageVisionDTO 视觉分析DTO
     * @return 分析结果
     */
    @Override
    public R visionAnalyze(AiImageVisionDTO imageVisionDTO) {
        String decision = decisionRoutingService.analyzeSecurity(imageVisionDTO);
        if (java.util.Objects.nonNull(decision)) {
            return R.ok(decision);
        }
        ChatModel chatModel = modelProvider.getAiVisionAssistant(imageVisionDTO.getModelName()).getKey();

        SystemMessage systemMessage = SystemMessage.from(PromptBuilder.render(OCR_IMAGE_SECURITY_SYSTEM));
        UserMessage imageMessage = UserMessage.from(ImageContent.from(imageVisionDTO.getImageBase64(), AUTO),
                TextContent.from(PromptBuilder.render(OCR_IMAGE_SECURITY_USER,
                        Map.of(AiImageVisionDTO.Fields.securityLevel, imageVisionDTO.getSecurityLevel()))
                        + PromptBuilder.render(OCR_IMAGE_SECURITY_USER_SCHEMA)));

        ChatResponse response = chatModel.chat(systemMessage, imageMessage);
        return R.ok(JSONRepairUtil.repair(response.aiMessage().text()));
    }

    /**
     * 保存远程媒体资源到本地
     * <p>
     * 下载远程文件或保存字节数组到本地存储 记录素材信息到日志表供后续管理 支持图片、视频、音频等多种媒体类型
     *
     * @param remoteUrl     远程资源URL（可选）
     * @param fileByte      文件字节数组（可选）
     * @param fileExtension 文件扩展名
     * @param materialType  素材类型
     * @param prompt        生成时使用的提示词
     * @param modelName     使用的模型名称
     * @return 本地存储的文件URL
     */
    private String saveRemoteMedia(String remoteUrl, byte[] fileByte, String fileExtension, String materialType,
                                   String prompt, String modelName) {
        // 从远程URL下载文件或使用提供的字节数组
        if (fileByte == null) {
            fileByte = HttpUtil.downloadBytes(remoteUrl);
        }

        R<Map<String, String>> uploadedR = remoteFileService.upload(new ByteArrayMultipartFile(
                StrUtil.format("{}{}", RandomUtil.randomString(6), fileExtension), null, null, fileByte));
        String localURL = MapUtil.getStr(uploadedR.getData(), "url");

        // 需要记录素材时创建日志记录
        if (materialType != null) {
            AiMaterialLogEntity logEntity = new AiMaterialLogEntity();
            logEntity.setMaterialType(materialType);
            logEntity.setOriginalUrl(remoteUrl);
            logEntity.setLocalUrl(localURL);
            logEntity.setMaterialStatus(MaterialStatusEnums.SUCCEED.getStatus());
            if (prompt != null) {
                logEntity.setPrompt(prompt);
            }

            if (modelName != null) {
                logEntity.setModelName(modelName);
            }

            materialLogMapper.insert(logEntity);
        }

        return localURL;
    }

}
