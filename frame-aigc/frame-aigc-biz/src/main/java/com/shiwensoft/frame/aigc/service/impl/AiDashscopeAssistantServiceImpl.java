package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.EnumUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.alibaba.dashscope.audio.omni.*;
import com.alibaba.dashscope.audio.qwen_tts_realtime.QwenTtsRealtime;
import com.alibaba.dashscope.audio.qwen_tts_realtime.QwenTtsRealtimeAudioFormat;
import com.alibaba.dashscope.audio.qwen_tts_realtime.QwenTtsRealtimeCallback;
import com.alibaba.dashscope.audio.qwen_tts_realtime.QwenTtsRealtimeConfig;
import com.alibaba.dashscope.audio.qwen_tts_realtime.QwenTtsRealtimeParam;
import com.alibaba.dashscope.aigc.multimodalconversation.AudioParameters;
import com.alibaba.dashscope.aigc.multimodalconversation.MultiModalConversation;
import com.alibaba.dashscope.aigc.multimodalconversation.MultiModalConversationParam;
import com.alibaba.dashscope.aigc.multimodalconversation.MultiModalConversationResult;
import com.alibaba.dashscope.common.MultiModalMessage;
import com.alibaba.dashscope.common.Role;
import com.alibaba.dashscope.embeddings.*;
import com.alibaba.dashscope.exception.NoApiKeyException;
import com.alibaba.dashscope.exception.UploadFileException;
import com.alibaba.dashscope.protocol.Protocol;
import com.google.gson.JsonObject;
import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.constant.VoiceTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiRealtimeAudioAppendDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeAudioSessionDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeAudioStartDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeTtsAppendDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeTtsStartDTO;
import com.shiwensoft.frame.aigc.dto.AiImageCompletionsDTO;
import com.shiwensoft.frame.aigc.dto.AiVoiceCompletionsDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.AiDashscopeAssistantService;
import com.shiwensoft.frame.aigc.service.VolcengineRealtimeVoiceService;
import com.shiwensoft.frame.aigc.support.audio.QwenRealtimeAsrSessionRegistry;
import com.shiwensoft.frame.aigc.support.audio.QwenRealtimeTtsSessionRegistry;
import com.shiwensoft.frame.aigc.support.audio.RealtimeSpeechRecognitionCapabilities;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * 阿里云 DashScope 助手服务实现。
 * <p>
 * 负责对接阿里云百炼平台的多模态能力，统一封装语音合成和多模态向量化等调用细节。
 * 当前类的职责主要包括：
 * <ul>
 * <li>根据业务 DTO 组装 DashScope 请求参数</li>
 * <li>处理音频等多模态输入输出的格式转换</li>
 * <li>将第三方响应转换为业务侧更易使用的返回结构</li>
 * </ul>
 *
 * @author frame
 * @date 2026-04-15
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiDashscopeAssistantServiceImpl implements AiDashscopeAssistantService {
    private static final String DEFAULT_REALTIME_URL = "wss://dashscope.aliyuncs.com/api-ws/v1/realtime";

    private static final long REALTIME_AUDIO_CLOSE_GRACE_SECONDS = 2L;

    static final long REALTIME_AUDIO_MAX_DURATION_SECONDS = 30L;

    private static final String PARAM_DIMENSION = "dimension";

    private static final String PARAM_WATERMARK = "watermark";

    /**
     * 模型提供者。
     */
    private final ModelProvider modelProvider;

    /**
     * 实时识别会话注册表
     */
    private final QwenRealtimeAsrSessionRegistry sessionRegistry;

    /**
     * 实时语音合成会话注册表
     */
    private final QwenRealtimeTtsSessionRegistry ttsSessionRegistry;

    /**
     * 火山引擎实时语音服务
     */
    private final VolcengineRealtimeVoiceService volcengineRealtimeVoiceService;

    /**
     * 音频转文本（语音识别）
     * <p>
     * 目前暂未实现该功能
     *
     * @param fileData      音频文件字节数据
     * @param aiModelEntity 模型配置信息
     * @return 识别的文本内容
     */
    @Override
    public String audioToText(byte[] fileData, AiModelEntity aiModelEntity) {
        throw new UnsupportedOperationException("暂不支持");
    }

    @Override
    public AiRealtimeAudioSessionDTO startRealtimeAudioSession(AiRealtimeAudioStartDTO request) {
        AiModelEntity model = getVoiceModel(request.getModelName(), request.getProvider());
        if (!RealtimeSpeechRecognitionCapabilities.supports(model)) {
            throw new IllegalStateException("当前模型不支持流式语音识别");
        }
        if (StrUtil.isNotBlank(request.getProvider())
                && !StrUtil.equalsIgnoreCase(request.getProvider(), model.getProvider())) {
            throw new IllegalStateException("语音识别模型与厂商不匹配");
        }
        if (isArkVoiceModel(model)) {
            AiRealtimeAudioSessionDTO session = volcengineRealtimeVoiceService.startRealtimeAudioSession(model);
            scheduleRealtimeAudioTimeout(session.getSessionId());
            return session;
        }

        Sinks.Many<ServerSentEvent<String>> sink = Sinks.many().replay().limit(32);
        String sessionId = IdUtil.fastSimpleUUID();
        OmniRealtimeConversation conversation = buildConversation(model, sessionId, sink);

        sessionRegistry.create(sessionId, conversation, sink);
        try {
            conversation.connect();
            conversation.updateSession(buildRealtimeConfig());
        } catch (NoApiKeyException e) {
            sessionRegistry.remove(sessionId);
            throw new IllegalStateException("实时语音识别 API Key 未配置", e);
        } catch (Exception e) {
            sessionRegistry.remove(sessionId);
            throw new IllegalStateException("实时语音识别会话创建失败", e);
        }

        AiRealtimeAudioSessionDTO session = AiRealtimeAudioSessionDTO.builder()
                .sessionId(sessionId)
                .modelName(model.getModelName())
                .provider(model.getProvider())
                .realtime(Boolean.TRUE)
                .build();
        scheduleRealtimeAudioTimeout(sessionId);
        return session;
    }

    @Override
    public void appendRealtimeAudioChunk(String sessionId, AiRealtimeAudioAppendDTO request) {
        Optional<QwenRealtimeAsrSessionRegistry.SessionHolder> holderOptional = sessionRegistry.get(sessionId);
        if (holderOptional.isEmpty()) {
            volcengineRealtimeVoiceService.appendRealtimeAudioChunk(sessionId, request);
            return;
        }

        if (StrUtil.isBlank(request.getAudio())) {
            throw new IllegalArgumentException("音频分片不能为空");
        }

        holderOptional.get().getConversation().appendAudio(request.getAudio());
    }

    @Override
    public Flux<ServerSentEvent<String>> subscribeRealtimeAudioEvents(String sessionId) {
        Optional<QwenRealtimeAsrSessionRegistry.SessionHolder> holderOptional = sessionRegistry.get(sessionId);
        if (holderOptional.isPresent()) {
            return holderOptional.get().getSink().asFlux();
        }
        return volcengineRealtimeVoiceService.subscribeRealtimeAudioEvents(sessionId);
    }

    @Override
    public void stopRealtimeAudioSession(String sessionId) {
        Optional<QwenRealtimeAsrSessionRegistry.SessionHolder> holderOptional = sessionRegistry.get(sessionId);
        if (holderOptional.isEmpty()) {
            volcengineRealtimeVoiceService.stopRealtimeAudioSession(sessionId);
            return;
        }
        QwenRealtimeAsrSessionRegistry.SessionHolder holder = holderOptional.get();
        if (!holder.getStopping().compareAndSet(false, true)) {
            return;
        }
        try {
            holder.getConversation().endSession();
        } catch (Exception e) {
            log.warn("结束实时识别会话失败, sessionId={}", sessionId, e);
            holder.getSink().tryEmitNext(buildRealtimeEvent("recognition-error", Map.of("message", "结束实时语音识别会话失败")));
            completeRealtimeAudioSession(sessionId, Map.of("sessionId", sessionId));
            return;
        }
        CompletableFuture.delayedExecutor(REALTIME_AUDIO_CLOSE_GRACE_SECONDS, TimeUnit.SECONDS)
                .execute(() -> completeRealtimeAudioSession(sessionId, Map.of("sessionId", sessionId)));
    }

    private void scheduleRealtimeAudioTimeout(String sessionId) {
        scheduleRealtimeAudioTimeout(sessionId,
                CompletableFuture.delayedExecutor(REALTIME_AUDIO_MAX_DURATION_SECONDS, TimeUnit.SECONDS),
                this::stopRealtimeAudioSession);
    }

    static void scheduleRealtimeAudioTimeout(String sessionId, Executor executor, Consumer<String> stopSession) {
        executor.execute(() -> stopSession.accept(sessionId));
    }

    @Override
    public AiRealtimeAudioSessionDTO startRealtimeTtsSession(AiRealtimeTtsStartDTO request) {
        AiModelEntity model = getTtsModel(request.getModelName(), request.getProvider());
        if (isArkVoiceModel(model)) {
            return volcengineRealtimeVoiceService.startRealtimeTtsSession(model, request);
        }

        Sinks.Many<ServerSentEvent<String>> sink = Sinks.many().replay().limit(32);
        String sessionId = IdUtil.fastSimpleUUID();
        QwenTtsRealtime synthesizer = buildSynthesizer(model, sessionId, sink);

        ttsSessionRegistry.create(sessionId, synthesizer, sink);
        try {
            synthesizer.connect();
            synthesizer.updateSession(buildTtsConfig(model, request));
        } catch (NoApiKeyException e) {
            ttsSessionRegistry.remove(sessionId);
            throw new IllegalStateException("实时语音合成 API Key 未配置", e);
        } catch (Exception e) {
            ttsSessionRegistry.remove(sessionId);
            throw new IllegalStateException("实时语音合成会话创建失败", e);
        }

        return AiRealtimeAudioSessionDTO.builder()
                .sessionId(sessionId)
                .modelName(model.getModelName())
                .provider(model.getProvider())
                .realtime(Boolean.TRUE)
                .build();
    }

    @Override
    public void appendRealtimeTtsText(String sessionId, AiRealtimeTtsAppendDTO request) {
        Optional<QwenRealtimeTtsSessionRegistry.SessionHolder> holderOptional = ttsSessionRegistry.get(sessionId);
        if (holderOptional.isEmpty()) {
            volcengineRealtimeVoiceService.appendRealtimeTtsText(sessionId, request);
            return;
        }

        if (StrUtil.isBlank(request.getText())) {
            throw new IllegalArgumentException("合成文本不能为空");
        }

        holderOptional.get().getSynthesizer().appendText(request.getText());
    }

    @Override
    public Flux<ServerSentEvent<String>> subscribeRealtimeTtsEvents(String sessionId) {
        Optional<QwenRealtimeTtsSessionRegistry.SessionHolder> holderOptional = ttsSessionRegistry.get(sessionId);
        if (holderOptional.isPresent()) {
            return holderOptional.get().getSink().asFlux();
        }
        return volcengineRealtimeVoiceService.subscribeRealtimeTtsEvents(sessionId);
    }

    @Override
    public void stopRealtimeTtsSession(String sessionId) {
        // 幂等结束：会话可能已在 session.finished 回调中被清理，缺失时直接返回，避免重复 DELETE 抛错刷日志
        Optional<QwenRealtimeTtsSessionRegistry.SessionHolder> holder = ttsSessionRegistry.get(sessionId);
        if (holder.isEmpty()) {
            volcengineRealtimeVoiceService.stopRealtimeTtsSession(sessionId);
            return;
        }
        try {
            // finish() 冲刷尾部文本，服务端合成完成后回调 session.finished 完成 SSE 并清理会话
            holder.get().getSynthesizer().finish();
        } catch (Exception e) {
            log.warn("结束实时语音合成会话失败, sessionId={}", sessionId, e);
        }
    }

    private QwenTtsRealtime buildSynthesizer(AiModelEntity model, String sessionId,
                                             Sinks.Many<ServerSentEvent<String>> sink) {
        QwenTtsRealtimeParam param = QwenTtsRealtimeParam.builder()
                .model(model.getModelName())
                .url(resolveRealtimeUrl(model))
                .apikey(model.getApiKey())
                .build();

        return new QwenTtsRealtime(param, new QwenTtsRealtimeCallback() {
            @Override
            public void onOpen() {
                sink.tryEmitNext(buildRealtimeEvent("session", Map.of("sessionId", sessionId)));
            }

            @Override
            public void onEvent(JsonObject message) {
                String type = message.has("type") ? message.get("type").getAsString() : "";
                switch (type) {
                    case "response.audio.delta" -> {
                        String delta = safeGet(message, "delta");
                        if (StrUtil.isNotBlank(delta)) {
                            sink.tryEmitNext(buildRealtimeEvent("audio", Map.of("audio", delta)));
                        }
                    }
                    case "response.done" ->
                            sink.tryEmitNext(buildRealtimeEvent("completed", Map.of("sessionId", sessionId)));
                    case "session.finished" -> {
                        sink.tryEmitNext(buildRealtimeEvent("done", Map.of("sessionId", sessionId)));
                        sink.tryEmitComplete();
                        ttsSessionRegistry.remove(sessionId);
                    }
                    default -> {
                    }
                }
            }

            @Override
            public void onClose(int code, String reason) {
                sink.tryEmitNext(buildRealtimeEvent("done", Map.of("code", code, "reason", Objects.requireNonNullElse(reason, ""))));
                sink.tryEmitComplete();
                ttsSessionRegistry.remove(sessionId);
            }
        });
    }

    private QwenTtsRealtimeConfig buildTtsConfig(AiModelEntity model, AiRealtimeTtsStartDTO request) {
        QwenTtsRealtimeConfig.QwenTtsRealtimeConfigBuilder<?, ?> builder = QwenTtsRealtimeConfig.builder()
                .voice(resolveTtsVoice(model, request.getVoice()))
                .responseFormat(QwenTtsRealtimeAudioFormat.PCM_24000HZ_MONO_16BIT)
                .mode(StrUtil.blankToDefault(request.getMode(), "server_commit"));

        if (request.getSpeechRate() != null) {
            builder.speechRate(request.getSpeechRate());
        }
        if (request.getVolume() != null) {
            builder.volume(request.getVolume());
        }
        if (request.getPitchRate() != null) {
            builder.pitchRate(request.getPitchRate());
        }
        return builder.build();
    }

    private String resolveTtsVoice(AiModelEntity model, String requestedVoice) {
        if (StrUtil.isNotBlank(requestedVoice)) {
            return requestedVoice;
        }
        if (StrUtil.isNotBlank(model.getExtData()) && JSONUtil.isTypeJSON(model.getExtData())) {
            String voice = JSONUtil.parseObj(model.getExtData()).getStr("timbre");
            if (StrUtil.isNotBlank(voice)) {
                return voice;
            }
        }
        return "Cherry";
    }

    private AiModelEntity getTtsModel(String modelName, String provider) {
        AiModelEntity model = modelProvider.resolveRuntimeVoiceModel(modelName, VoiceTypeEnums.TEXT_TO_SPEECH);
        if (Objects.isNull(model)) {
            throw new IllegalStateException("语音合成模型不存在");
        }
        return model;
    }

    private boolean isArkVoiceModel(AiModelEntity model) {
        return model != null && StrUtil.equals(model.getProvider(), ModelSupportEnums.ARK_DOUBAO_TTS_2_0.getProvider());
    }


    /**
     * 调用 DashScope 文本转语音接口，返回完整音频字节流。
     *
     * @param aiModelEntity DashScope 模型配置
     * @param audioModelDTO 语音合成参数
     * @return 合成后的音频二进制内容
     */
    @Override
    @SneakyThrows
    public byte[] textToAudio(AiModelEntity aiModelEntity, AiVoiceCompletionsDTO audioModelDTO) {
        // 实时语音模型（qwen-tts-realtime 系列）仅支持 WebSocket 调用，需走实时通道收齐音频后转 WAV
        if (isRealtimeModel(aiModelEntity)) {
            return realtimeTextToAudio(aiModelEntity, audioModelDTO);
        }
        String baseUrl = aiModelEntity.getBaseUrl();
        MultiModalConversation conversation = StrUtil.isNotBlank(baseUrl)
                ? new MultiModalConversation(Protocol.HTTP.getValue(), baseUrl)
                : new MultiModalConversation();
        MultiModalConversationResult result = conversation.call(buildQwenTtsParam(aiModelEntity, audioModelDTO));
        return extractAudioBytes(result);
    }

    @Override
    @SneakyThrows
    public List<String> generateImages(AiImageCompletionsDTO imageCompletionsDTO, AiModelEntity aiModelEntity) {
        String baseUrl = aiModelEntity.getBaseUrl();
        MultiModalConversation conversation = StrUtil.isNotBlank(baseUrl)
                ? new MultiModalConversation(Protocol.HTTP.getValue(), baseUrl)
                : new MultiModalConversation();
        MultiModalConversationResult result = conversation.call(buildQwenImageParam(aiModelEntity, imageCompletionsDTO));
        List<String> imageUrls = extractImageUrls(result);
        if (imageUrls.isEmpty()) {
            throw new CheckedException("DashScope 图片生成失败，未返回图像结果");
        }
        return imageUrls;
    }

    private MultiModalConversationParam buildQwenImageParam(AiModelEntity aiModelEntity,
                                                            AiImageCompletionsDTO imageCompletionsDTO) {
        var builder = MultiModalConversationParam.builder()
                .apiKey(aiModelEntity.getApiKey())
                .model(aiModelEntity.getModelName())
                .messages(Collections.singletonList(buildQwenImageMessage(imageCompletionsDTO)))
                .n(resolveQwenImageCount(imageCompletionsDTO))
                .watermark(resolveQwenImageWatermark(aiModelEntity))
                .promptExtend(Boolean.TRUE)
                .size(resolveQwenImageSize(imageCompletionsDTO.getImageSize()));

        if (StrUtil.isNotBlank(imageCompletionsDTO.getNegativePrompt())) {
            builder.negativePrompt(imageCompletionsDTO.getNegativePrompt());
        }

        Integer seed = resolveQwenImageSeed(imageCompletionsDTO);
        if (Objects.nonNull(seed)) {
            builder.seed(seed);
        }

        return builder.build();
    }

    private MultiModalMessage buildQwenImageMessage(AiImageCompletionsDTO imageCompletionsDTO) {
        List<Map<String, Object>> content = new ArrayList<>();
        collectQwenReferenceImages(imageCompletionsDTO)
                .forEach(image -> content.add(Map.of("image", image)));
        content.add(Map.of("text", StrUtil.blankToDefault(imageCompletionsDTO.getPrompt(), StrUtil.EMPTY)));
        return MultiModalMessage.builder()
                .role(Role.USER.getValue())
                .content(content)
                .build();
    }

    private List<String> collectQwenReferenceImages(AiImageCompletionsDTO imageCompletionsDTO) {
        if (imageCompletionsDTO.getImages() != null && !imageCompletionsDTO.getImages().isEmpty()) {
            return imageCompletionsDTO.getImages().stream().filter(StrUtil::isNotBlank).limit(3).toList();
        }
        if (StrUtil.isNotBlank(imageCompletionsDTO.getImage())) {
            return List.of(imageCompletionsDTO.getImage());
        }
        return Collections.emptyList();
    }

    private int resolveQwenImageCount(AiImageCompletionsDTO imageCompletionsDTO) {
        return Math.min(Math.max(imageCompletionsDTO.getBatchSize(), 1), 6);
    }

    private Boolean resolveQwenImageWatermark(AiModelEntity aiModelEntity) {
        JSONObject imageDefaults = resolveQwenImageDefaults(aiModelEntity);
        Boolean watermark = imageDefaults.getBool(PARAM_WATERMARK);
        return Objects.nonNull(watermark) ? watermark : Boolean.FALSE;
    }

    private JSONObject resolveQwenImageDefaults(AiModelEntity aiModelEntity) {
        if (Objects.isNull(aiModelEntity) || StrUtil.isBlank(aiModelEntity.getExtData())
                || !JSONUtil.isTypeJSON(aiModelEntity.getExtData())) {
            return new JSONObject();
        }
        JSONObject image = JSONUtil.parseObj(aiModelEntity.getExtData()).getJSONObject("image");
        if (Objects.isNull(image)) {
            return new JSONObject();
        }
        JSONObject defaults = image.getJSONObject("defaults");
        return Objects.nonNull(defaults) ? defaults : new JSONObject();
    }

    private String resolveQwenImageSize(String imageSize) {
        return StrUtil.blankToDefault(imageSize, "2048x2048").replace('x', '*');
    }

    private Integer resolveQwenImageSeed(AiImageCompletionsDTO imageCompletionsDTO) {
        if (imageCompletionsDTO.getSeed() <= 0 || imageCompletionsDTO.getSeed() > Integer.MAX_VALUE) {
            return null;
        }
        return (int) imageCompletionsDTO.getSeed();
    }

    private List<String> extractImageUrls(MultiModalConversationResult result) {
        if (result == null || result.getOutput() == null || result.getOutput().getChoices() == null) {
            return Collections.emptyList();
        }
        return result.getOutput().getChoices().stream()
                .filter(Objects::nonNull)
                .flatMap(choice -> choice.getMessage() == null || choice.getMessage().getContent() == null
                        ? Stream.empty()
                        : choice.getMessage().getContent().stream())
                .map(item -> item.get("image"))
                .filter(Objects::nonNull)
                .map(Object::toString)
                .filter(StrUtil::isNotBlank)
                .toList();
    }

    /**
     * 通过 WebSocket 实时通道一次性合成：提交整段文本后收齐所有音频分片，转为 WAV 字节返回。
     * <p>
     * 适用于 qwen-tts-realtime 系列模型在非流式（生成到文件）场景下的调用。
     *
     * @param model         实时语音合成模型配置
     * @param audioModelDTO 语音合成参数
     * @return WAV 音频字节数组（24kHz/mono/16bit）
     */
    @SneakyThrows
    private byte[] realtimeTextToAudio(AiModelEntity model, AiVoiceCompletionsDTO audioModelDTO) {
        ByteArrayOutputStream pcmBuffer = new ByteArrayOutputStream();
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> errorRef = new AtomicReference<>();

        QwenTtsRealtimeParam param = QwenTtsRealtimeParam.builder()
                .model(model.getModelName())
                .url(resolveRealtimeUrl(model))
                .apikey(model.getApiKey())
                .build();

        QwenTtsRealtime synthesizer = new QwenTtsRealtime(param, new QwenTtsRealtimeCallback() {
            @Override
            public void onOpen() {
            }

            @Override
            public void onEvent(JsonObject message) {
                String type = message.has("type") ? message.get("type").getAsString() : "";
                if ("response.audio.delta".equals(type)) {
                    String delta = safeGet(message, "delta");
                    if (StrUtil.isNotBlank(delta)) {
                        byte[] chunk = Base64.decode(delta);
                        synchronized (pcmBuffer) {
                            pcmBuffer.writeBytes(chunk);
                        }
                    }
                } else if ("session.finished".equals(type)) {
                    latch.countDown();
                } else if (type.contains("error")) {
                    String msg = safeGet(message, "message");
                    if (StrUtil.isBlank(msg) && message.has("error") && message.get("error").isJsonObject()) {
                        msg = safeGet(message.getAsJsonObject("error"), "message");
                    }
                    errorRef.set(StrUtil.blankToDefault(msg, "实时语音合成失败"));
                    latch.countDown();
                }
            }

            @Override
            public void onClose(int code, String reason) {
                latch.countDown();
            }
        });

        try {
            synthesizer.connect();
            QwenTtsRealtimeConfig config = QwenTtsRealtimeConfig.builder()
                    .voice(resolveTtsVoice(model, audioModelDTO.getVoice()))
                    .responseFormat(QwenTtsRealtimeAudioFormat.PCM_24000HZ_MONO_16BIT)
                    .mode("server_commit")
                    .speechRate((float) audioModelDTO.getSpeed())
                    .build();
            synthesizer.updateSession(config);
            synthesizer.appendText(audioModelDTO.getInput());
            synthesizer.finish();
            if (!latch.await(60, TimeUnit.SECONDS)) {
                throw new CheckedException("实时语音合成超时");
            }
        } finally {
            synthesizer.close();
        }

        if (errorRef.get() != null) {
            throw new CheckedException("实时语音合成失败：" + errorRef.get());
        }
        byte[] pcmBytes = pcmBuffer.toByteArray();
        if (pcmBytes.length == 0) {
            throw new CheckedException("实时语音合成未返回音频数据");
        }
        return convertPcmToWav(pcmBytes, QwenTtsRealtimeAudioFormat.PCM_24000HZ_MONO_16BIT.getSampleRate(), 1, 16);
    }

    private boolean isRealtimeModel(AiModelEntity model) {
        return model != null && StrUtil.containsIgnoreCase(model.getModelName(), "realtime");
    }

    /**
     * 将 PCM 原始音频数据封装为 WAV 字节（追加 44 字节标准 WAV 头）。
     *
     * @param pcmData       PCM 原始音频
     * @param sampleRate    采样率
     * @param channels      声道数
     * @param bitsPerSample 每样本位数
     * @return WAV 格式字节数组
     */
    private byte[] convertPcmToWav(byte[] pcmData, int sampleRate, int channels, int bitsPerSample) {
        int byteRate = sampleRate * channels * bitsPerSample / 8;
        int blockAlign = channels * bitsPerSample / 8;

        ByteBuffer header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        header.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        header.putInt(36 + pcmData.length);
        header.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        header.put("fmt ".getBytes(StandardCharsets.US_ASCII));
        header.putInt(16);
        header.putShort((short) 1);
        header.putShort((short) channels);
        header.putInt(sampleRate);
        header.putInt(byteRate);
        header.putShort((short) blockAlign);
        header.putShort((short) bitsPerSample);
        header.put("data".getBytes(StandardCharsets.US_ASCII));
        header.putInt(pcmData.length);

        byte[] wav = new byte[44 + pcmData.length];
        System.arraycopy(header.array(), 0, wav, 0, 44);
        System.arraycopy(pcmData, 0, wav, 44, pcmData.length);
        return wav;
    }

    private OmniRealtimeConversation buildConversation(AiModelEntity model, String sessionId,
                                                       Sinks.Many<ServerSentEvent<String>> sink) {
        OmniRealtimeParam param = OmniRealtimeParam.builder()
                .model(model.getModelName())
                .url(resolveRealtimeUrl(model))
                .apikey(model.getApiKey())
                .build();

        return new OmniRealtimeConversation(param, new OmniRealtimeCallback() {
            @Override
            public void onOpen() {
                sink.tryEmitNext(buildRealtimeEvent("session", Map.of("sessionId", sessionId)));
            }

            @Override
            public void onEvent(JsonObject message) {
                String type = message.has("type") ? message.get("type").getAsString() : "";
                switch (type) {
                    case "conversation.item.input_audio_transcription.text" -> {
                        String text = safeGet(message, "text");
                        String stash = safeGet(message, "stash");
                        sink.tryEmitNext(buildRealtimeEvent("text", Map.of("text", text + stash)));
                    }
                    case "conversation.item.input_audio_transcription.completed" -> {
                        String transcript = safeGet(message, "transcript");
                        sink.tryEmitNext(buildRealtimeEvent("completed", Map.of("text", transcript, "transcript", transcript)));
                    }
                    default -> {
                    }
                }
            }

            @Override
            public void onClose(int code, String reason) {
                completeRealtimeAudioSession(sessionId,
                        Map.of("code", code, "reason", Objects.requireNonNullElse(reason, "")));
            }
        });
    }

    private void completeRealtimeAudioSession(String sessionId, Map<String, Object> payload) {
        sessionRegistry.get(sessionId).ifPresent(holder -> {
            if (!holder.getFinished().compareAndSet(false, true)) {
                return;
            }
            holder.getSink().tryEmitNext(buildRealtimeEvent("done", payload));
            holder.getSink().tryEmitComplete();
            sessionRegistry.remove(sessionId);
        });
    }

    private OmniRealtimeConfig buildRealtimeConfig() {
        OmniRealtimeTranscriptionParam transcriptionParam = new OmniRealtimeTranscriptionParam();
        transcriptionParam.setLanguage("zh");
        transcriptionParam.setInputAudioFormat("pcm");
        transcriptionParam.setInputSampleRate(16000);

        return OmniRealtimeConfig.builder()
                .modalities(Collections.singletonList(OmniRealtimeModality.TEXT))
                .transcriptionConfig(transcriptionParam)
                .build();
    }

    private AiModelEntity getVoiceModel(String modelName, String provider) {
        AiModelEntity model = modelProvider.resolveRuntimeVoiceModel(modelName, VoiceTypeEnums.SPEECH_TO_TEXT);

        if (Objects.isNull(model)) {
            throw new IllegalStateException("语音识别模型不存在");
        }
        return model;
    }

    private String resolveRealtimeUrl(AiModelEntity model) {
        if (StrUtil.startWithIgnoreCase(model.getBaseUrl(), "ws")) {
            return model.getBaseUrl();
        }
        return DEFAULT_REALTIME_URL;
    }

    private String safeGet(JsonObject message, String key) {
        return message.has(key) && !message.get(key).isJsonNull() ? message.get(key).getAsString() : "";
    }

    private ServerSentEvent<String> buildRealtimeEvent(String event, Map<String, Object> payload) {
        return ServerSentEvent.<String>builder()
                .event(event)
                .data(JSONUtil.toJsonStr(payload))
                .build();
    }

    /**
     * 构造文本转语音请求参数。
     * <p>
     * 优先使用请求中显式传入的音色，其次尝试读取模型扩展配置中的默认音色，最后回退到系统默认音色。
     *
     * @param aiModelEntity DashScope 模型配置
     * @param audioModelDTO 语音合成参数
     * @return DashScope TTS 请求参数
     */
    MultiModalConversationParam buildQwenTtsParam(AiModelEntity aiModelEntity, AiVoiceCompletionsDTO audioModelDTO) {
        MultiModalConversationParam.MultiModalConversationParamBuilder<?, ?> builder =
                MultiModalConversationParam.builder()
                        .apiKey(aiModelEntity.getApiKey())
                        .model(aiModelEntity.getModelName())
                        .text(audioModelDTO.getInput());

        if (StrUtil.isNotBlank(audioModelDTO.getVoice())) {
            builder.voice(EnumUtil.fromString(AudioParameters.Voice.class, audioModelDTO.getVoice().toUpperCase()));
        } else if (StrUtil.isNotBlank(aiModelEntity.getExtData()) && JSONUtil.isTypeJSON(aiModelEntity.getExtData())) {
            String voice = JSONUtil.parseObj(aiModelEntity.getExtData()).getStr("timbre");
            if (StrUtil.isNotBlank(voice)) {
                builder.voice(EnumUtil.fromString(AudioParameters.Voice.class, voice.toUpperCase()));
            }
        } else {
            builder.voice(AudioParameters.Voice.CHERRY);
        }
        return builder.build();
    }


    /**
     * 从语音合成响应中提取音频字节。
     * <p>
     * DashScope 可能直接返回 Base64 音频内容，也可能返回可下载的 URL，这里统一转换为字节数组。
     *
     * @param result DashScope 语音合成响应
     * @return 音频字节内容
     */
    byte[] extractAudioBytes(MultiModalConversationResult result) {
        if (result == null || result.getOutput() == null || result.getOutput().getAudio() == null) {
            throw new CheckedException("DashScope 语音合成失败，未返回音频结果");
        }

        String audioData = result.getOutput().getAudio().getData();
        if (audioData != null && !audioData.isBlank()) {
            return Base64.decode(audioData);
        }

        String audioUrl = result.getOutput().getAudio().getUrl();
        if (audioUrl != null && !audioUrl.isBlank()) {
            return cn.hutool.http.HttpUtil.downloadBytes(audioUrl);
        }

        throw new CheckedException("DashScope 语音合成失败，未返回可用的音频数据");
    }

    static MultiModalEmbeddingParam buildMultimodalEmbeddingParam(AiModelEntity aiModelEntity,
            List<MultiModalEmbeddingItemBase> fileList) {
        var builder = MultiModalEmbeddingParam.builder()
                .apiKey(aiModelEntity.getApiKey())
                .model(aiModelEntity.getModelName())
                .contents(fileList);

        if (Objects.nonNull(aiModelEntity.getDimensions()) && aiModelEntity.getDimensions() > 0) {
            builder.parameter(PARAM_DIMENSION, aiModelEntity.getDimensions());
        }

        return builder.build();
    }

    /**
     * 多模态内容向量化
     * <p>
     * 支持文本、图像、音频、视频等多种模态的向量化处理。
     * 用于多模态内容的相似度检索和匹配，文本直接传入，其他类型需要Base64编码
     *
     * @param aiModelEntity DashScope 多模态向量模型配置
     * @param base64   文本内容或Base64编码的媒体内容
     * @param fileType 文件类型：Chat(文本)/Image/Voice/Video
     * @return 向量化结果的Double列表
     * @throws NoApiKeyException   API密钥无效时抛出
     * @throws UploadFileException 文件上传失败时抛出
     * @throws CheckedException    模型不存在时抛出
     */
    @Override
    public List<Double> multimodal(AiModelEntity aiModelEntity, String base64, String fileType)
            throws NoApiKeyException, UploadFileException {
        if (Objects.isNull(aiModelEntity)) {
            throw new CheckedException("DashScope 多模态向量模型配置不能为空");
        }

        List<MultiModalEmbeddingItemBase> fileList = new ArrayList<>();

        // 文本类型
        if (ModelTypeEnums.CHAT.getType().equals(fileType)) {
            fileList.add(new MultiModalEmbeddingItemText(base64));
        }

        // 图片类型
        if (ModelTypeEnums.IMAGE.getType().equals(fileType)) {
            fileList.add(new MultiModalEmbeddingItemImage(base64));
        }

        // 音频类型
        if (ModelTypeEnums.VOICE.getType().equals(fileType)) {
            fileList.add(new MultiModalEmbeddingItemAudio(base64));
        }

        // 视频类型
        if (ModelTypeEnums.VIDEO.getType().equals(fileType)) {
            fileList.add(new MultiModalEmbeddingItemVideo(base64));
        }

        MultiModalEmbeddingParam param = buildMultimodalEmbeddingParam(aiModelEntity, fileList);

        // 多模态嵌入调用
        String baseUrl = aiModelEntity.getBaseUrl();
        MultiModalEmbedding embedding = StrUtil.isNotBlank(baseUrl)
                ? new MultiModalEmbedding(baseUrl)
                : new MultiModalEmbedding();
        MultiModalEmbeddingResult multiModalEmbeddingResult = embedding.call(param);
        return multiModalEmbeddingResult.getOutput().getEmbeddings().get(0).getEmbedding();
    }

}
