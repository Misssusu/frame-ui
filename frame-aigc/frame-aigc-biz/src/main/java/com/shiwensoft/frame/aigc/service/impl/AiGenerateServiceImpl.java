package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.admin.api.utils.ByteArrayMultipartFile;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.config.properties.CosyVoiceProperties;
import com.shiwensoft.frame.aigc.config.properties.SenseVoiceProperties;
import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.constant.VoiceTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiGenerateDTO;
import com.shiwensoft.frame.aigc.dto.AiVoiceCompletionsDTO;
import com.shiwensoft.frame.aigc.dto.GiteeAiAudioTranscriptionDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.AiAssistantGiteeService;
import com.shiwensoft.frame.aigc.service.AiAssistantSiliconflowService;
import com.shiwensoft.frame.aigc.service.AiDashscopeAssistantService;
import com.shiwensoft.frame.aigc.service.AiGenerateService;
import com.shiwensoft.frame.aigc.service.VolcengineRealtimeVoiceService;
import com.shiwensoft.frame.aigc.service.DeepSeekVoiceService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Objects;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.GEN_TEXT;

/**
 * AI内容生成服务实现类
 * <p>
 * 提供文本和音频的相互转换功能 支持多种模型进行音频识别和语音合成 使用提示词模板生成结构化文本
 *
 * @author frame
 * @date 2024/6/17
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiGenerateServiceImpl implements AiGenerateService {

    /**
     * 阿里云AI助手服务 用于音频转文本备选方案
     */
    private final AiDashscopeAssistantService aiDashscopeAssistantService;

    /**
     * 火山引擎实时语音服务
     */
    private final VolcengineRealtimeVoiceService volcengineRealtimeVoiceService;

    private final DeepSeekVoiceService deepSeekVoiceService;

    /**
     * 模型提供者 管理多种模型实例
     */
    private final ModelProvider modelProvider;

    /**
     * 生成结构化文本
     * <p>
     * 使用提示词模板和条件生成文本 支持动态指定AI模型
     *
     * @param generateDTO 包含提示词和条件的输入参数
     * @return 生成的文本内容
     */
    @Override
    public String generateText(AiGenerateDTO generateDTO) {
        String rendered = PromptBuilder.render(GEN_TEXT, Map.of(
                "prompt", generateDTO.getPrompt(),
                "conditions", generateDTO.getConditions()
        ));
        return modelProvider.getAiAssistant(generateDTO.getModelName()).getValue().chat(rendered);
    }

    /**
     * 选择功能（未实现）
     *
     * @param conversationId 会话ID
     * @param description    描述
     * @return null
     */
    @Override
    public String selectFunction(String conversationId, String description) {
        return null;
    }

    /**
     * 音频转文本
     * <p>
     * 使用SenseVoice或阿里云模型 将音频数据识别为文本内容
     *
     * @param fileData 音频文件字节数组
     * @return 识别后的文本内容
     */
    @Override
    public String generateTextByAudio(byte[] fileData, String modelName, String provider) {
        // 1. 获取知识库配置
        AiKnowledgeProperties knowledgeProperties = SpringUtil.getBean(AiKnowledgeProperties.class);

        // 2. 检查 SenseVoice 本地服务是否启用且为私有化部署
        if (knowledgeProperties.getSenseVoice().isEnabled()
                && knowledgeProperties.getSenseVoice().isPrivate()) {
            GiteeAiAudioTranscriptionDTO.Response response = new GiteeAiAudioTranscriptionDTO.Response();
            response.setText(callLocalSenseVoiceService(fileData, knowledgeProperties.getSenseVoice()));
            return JSONUtil.toJsonStr(response);
        }

        // 3. 按前端选中模型或默认语音识别模型执行
        AiModelEntity voiceModel = modelProvider.resolveRuntimeVoiceModel(modelName, VoiceTypeEnums.SPEECH_TO_TEXT);

        if (Objects.isNull(voiceModel)) {
            return "语音识别模型不存在";
        }

        if (StrUtil.equals(voiceModel.getProvider(), "DeepSeek")) {
            return deepSeekVoiceService.transcribe(voiceModel, fileData);
        }

        // 4. 根据 provider 分发到不同的实现（Siliconflow、Gitee、其他云服务）
        if (voiceModel.getProvider().equals(ModelSupportEnums.SILICONFLOW_SENSE_VOICE_SMALL.getProvider())) {
            AiAssistantSiliconflowService fileAssistant = modelProvider
                    .getSiliconflowAssistant(voiceModel.getName());
            ByteArrayMultipartFile byteArrayMultipartFile = new ByteArrayMultipartFile("upload.wav", "upload.wav", null,
                    fileData);
            return fileAssistant.audioToText(byteArrayMultipartFile, voiceModel.getModelName());
        }

        if (voiceModel.getProvider().equals(ModelSupportEnums.GITEE_SENSE_VOICE_SMALL.getProvider())) {
            AiAssistantGiteeService fileAssistant = modelProvider.getGiteeAssistant(voiceModel.getName());
            ByteArrayMultipartFile byteArrayMultipartFile = new ByteArrayMultipartFile("upload.wav", "upload.wav", null,
                    fileData);
            return JSONUtil.toJsonStr(fileAssistant.audioTranscription(byteArrayMultipartFile, voiceModel.getModelName()));
        }

        return "当前语音识别模型暂不支持同步识别";
    }

    /**
     * 文本转音频
     * <p>
     * 使用GPT-SoVITS模型进行语音合成 返回Base64编码的音频数据
     *
     * @param text 待合成的文本内容
     * @return Base64编码的音频数据
     */
    @Override
    @SneakyThrows
    public String generateAudioByText(String text) {
        // 1. 获取知识库配置
        AiKnowledgeProperties knowledgeProperties = SpringUtil.getBean(AiKnowledgeProperties.class);

        // 2. 检查 CosyVoice 本地服务是否启用且为私有化部署
        if (knowledgeProperties.getCosyVoice().isEnabled()
                && knowledgeProperties.getCosyVoice().isPrivate()) {
            return callLocalCosyVoiceService(text, knowledgeProperties.getCosyVoice());
        }

        // 3. 使用默认语音合成模型
        AiModelEntity selectedVoiceModel = modelProvider.resolveRuntimeVoiceModel(null, VoiceTypeEnums.TEXT_TO_SPEECH);
        if (Objects.isNull(selectedVoiceModel)) {
            return "未找到默认语音合成模型";
        }

        if (StrUtil.equals(selectedVoiceModel.getProvider(), "DeepSeek")) {
            AiVoiceCompletionsDTO input = new AiVoiceCompletionsDTO();
            input.setInput(text);
            return Base64.encode(deepSeekVoiceService.synthesize(selectedVoiceModel, input));
        }

        if (isDashscopeQwenTtsModel(selectedVoiceModel)) {
            AiVoiceCompletionsDTO audioModelDTO = new AiVoiceCompletionsDTO();
            audioModelDTO.setInput(text);
            return Base64.encode(aiDashscopeAssistantService.textToAudio(selectedVoiceModel, audioModelDTO));
        }

        if (isVolcengineTtsModel(selectedVoiceModel)) {
            AiVoiceCompletionsDTO audioModelDTO = new AiVoiceCompletionsDTO();
            audioModelDTO.setInput(text);
            return Base64.encode(volcengineRealtimeVoiceService.textToAudio(selectedVoiceModel, audioModelDTO));
        }

        if (!isSiliconflowTextToSpeechModel(selectedVoiceModel)) {
            return "暂不支持当前音频模型";
        }

        AiAssistantSiliconflowService fileAssistant = modelProvider
                .getSiliconflowAssistant(selectedVoiceModel.getName());
        AiVoiceCompletionsDTO audioModelDTO = new AiVoiceCompletionsDTO();
        audioModelDTO.setInput(text);
        audioModelDTO.setModel(selectedVoiceModel.getModelName());

        // timbre
        audioModelDTO.setVoice(StrUtil.format("{}:{}", selectedVoiceModel.getModelName(),
                JSONUtil.parseObj(selectedVoiceModel.getExtData()).getStr("timbre")));
        Resource resource = fileAssistant.textToAudio(audioModelDTO);
        return Base64.encode(resource.getContentAsByteArray());
    }

    private boolean isSiliconflowTextToSpeechModel(AiModelEntity aiModelEntity) {
        return StrUtil.equals(aiModelEntity.getProvider(), ModelSupportEnums.SILICONFLOW_SENSE_VOICE_SMALL.getProvider());
    }

    private boolean isDashscopeQwenTtsModel(AiModelEntity aiModelEntity) {
        return StrUtil.equals(aiModelEntity.getProvider(), ModelSupportEnums.ALIYUN_COSYVOICE_V1.getProvider());
    }

    private boolean isVolcengineTtsModel(AiModelEntity aiModelEntity) {
        return StrUtil.equals(aiModelEntity.getProvider(), ModelSupportEnums.ARK_DOUBAO_TTS_2_0.getProvider())
                && isTextToSpeechModel(aiModelEntity);
    }

    private boolean isTextToSpeechModel(AiModelEntity aiModelEntity) {
        if (StrUtil.isBlank(aiModelEntity.getExtData()) || !JSONUtil.isTypeJSON(aiModelEntity.getExtData())) {
            return true;
        }
        return JSONUtil.parseObj(aiModelEntity.getExtData()).getInt("voiceType", VoiceTypeEnums.TEXT_TO_SPEECH.getType())
                == VoiceTypeEnums.TEXT_TO_SPEECH.getType();
    }

    /**
     * 调用本地 SenseVoice 服务进行语音识别
     *
     * @param fileData 音频文件字节数组
     * @param config   SenseVoice 配置
     * @return 识别后的文本内容
     */
    private String callLocalSenseVoiceService(byte[] fileData, SenseVoiceProperties config) {
        try {
            // 构建 API 端点 URL
            String apiUrl = config.getBaseUrl() + "/api/v1/asr";
            log.info("调用本地 SenseVoice 服务: {}", apiUrl);

            // 使用 Hutool HttpRequest 发送 multipart/form-data 请求
            String responseBody = HttpRequest.post(apiUrl)
                    .timeout(config.getConnectTimeout() * 1000)  // 转换为毫秒
                    .setReadTimeout(config.getReadTimeout() * 1000)
                    .form("files", fileData, "audio.wav")  // 音频文件
                    .form("lang", config.getDefaultLanguage())  // 语言参数
                    .execute()
                    .body();

            log.debug("SenseVoice 响应: {}", responseBody);

            // 解析响应 JSON
            JSONObject jsonResponse = JSONUtil.parseObj(responseBody);
            JSONArray resultArray = jsonResponse.getJSONArray("result");

            if (resultArray == null || resultArray.isEmpty()) {
                log.warn("SenseVoice 返回空结果");
                return "语音识别结果为空";
            }

            // 获取第一个结果的 clean_text（清洗后的纯文本）
            JSONObject firstResult = resultArray.getJSONObject(0);
            String cleanText = firstResult.getStr("clean_text");

            log.info("SenseVoice 识别成功，文本长度: {}", cleanText.length());
            return cleanText;

        } catch (Exception e) {
            log.error("调用本地 SenseVoice 服务失败: {}", e.getMessage(), e);
            return "语音识别失败: " + e.getMessage();
        }
    }

    /**
     * 调用本地 CosyVoice 服务进行语音合成
     *
     * @param text   待合成的文本内容
     * @param config CosyVoice 配置
     * @return Base64 编码的音频数据
     */
    private String callLocalCosyVoiceService(String text, CosyVoiceProperties config) {
        try {
            // 构建 API 端点 URL - FastAPI 预训练音色模式
            String apiUrl = config.getBaseUrl() + "/inference_sft";
            log.info("调用本地 CosyVoice 服务: {}", apiUrl);

            // 使用 Hutool HttpRequest 发送 multipart/form-data 请求
            // FastAPI 接口参数: tts_text (要合成的文本), spk_id (音色ID)
            byte[] pcmData = HttpRequest.post(apiUrl)
                    .timeout(config.getConnectTimeout() * 1000)      // 连接超时（毫秒）
                    .setReadTimeout(config.getReadTimeout() * 1000)  // 读取超时（毫秒）
                    .form("tts_text", text)                          // 合成文本
                    .form("spk_id", config.getDefaultVoice())        // 音色ID
                    .execute()
                    .bodyBytes();

            if (pcmData == null || pcmData.length == 0) {
                log.warn("CosyVoice 返回空的音频数据");
                return "语音合成结果为空";
            }

            // 将 PCM 数据转换为完整的 WAV 格式（添加 WAV 文件头）
            byte[] wavData = convertPcmToWav(pcmData, config.getSampleRate(), config.getChannels(), config.getBitsPerSample());

            // 将 WAV 音频字节流转换为 Base64 编码
            String audioBase64 = Base64.encode(wavData);

            log.info("CosyVoice 合成成功，PCM 数据长度: {} 字节，WAV 数据长度: {} 字节，Base64 长度: {}",
                    pcmData.length, wavData.length, audioBase64.length());
            return audioBase64;

        } catch (Exception e) {
            log.error("调用本地 CosyVoice 服务失败: {}", e.getMessage(), e);
            return "语音合成失败: " + e.getMessage();
        }
    }

    /**
     * 将 PCM 原始音频数据转换为 WAV 格式
     *
     * @param pcmData       PCM 原始音频字节数组
     * @param sampleRate    采样率（Hz），CosyVoice 默认 22050
     * @param channels      声道数（1=单声道，2=立体声）
     * @param bitsPerSample 每样本位数（通常为 16）
     * @return 完整的 WAV 格式音频字节数组
     */
    private byte[] convertPcmToWav(byte[] pcmData, int sampleRate, int channels, int bitsPerSample) {
        int pcmDataLength = pcmData.length;
        int byteRate = sampleRate * channels * bitsPerSample / 8;
        int blockAlign = channels * bitsPerSample / 8;

        // WAV 文件总长度 = 44 字节头部 + PCM 数据长度
        byte[] wavData = new byte[44 + pcmDataLength];

        // RIFF chunk descriptor
        wavData[0] = 'R';  // ChunkID
        wavData[1] = 'I';
        wavData[2] = 'F';
        wavData[3] = 'F';

        // ChunkSize = 36 + PCM 数据长度
        int chunkSize = 36 + pcmDataLength;
        wavData[4] = (byte) (chunkSize & 0xff);
        wavData[5] = (byte) ((chunkSize >> 8) & 0xff);
        wavData[6] = (byte) ((chunkSize >> 16) & 0xff);
        wavData[7] = (byte) ((chunkSize >> 24) & 0xff);

        wavData[8] = 'W';  // Format
        wavData[9] = 'A';
        wavData[10] = 'V';
        wavData[11] = 'E';

        // fmt sub-chunk
        wavData[12] = 'f';  // Subchunk1ID
        wavData[13] = 'm';
        wavData[14] = 't';
        wavData[15] = ' ';

        wavData[16] = 16;  // Subchunk1Size (16 for PCM)
        wavData[17] = 0;
        wavData[18] = 0;
        wavData[19] = 0;

        wavData[20] = 1;   // AudioFormat (1 for PCM)
        wavData[21] = 0;

        wavData[22] = (byte) channels;  // NumChannels
        wavData[23] = 0;

        // SampleRate
        wavData[24] = (byte) (sampleRate & 0xff);
        wavData[25] = (byte) ((sampleRate >> 8) & 0xff);
        wavData[26] = (byte) ((sampleRate >> 16) & 0xff);
        wavData[27] = (byte) ((sampleRate >> 24) & 0xff);

        // ByteRate
        wavData[28] = (byte) (byteRate & 0xff);
        wavData[29] = (byte) ((byteRate >> 8) & 0xff);
        wavData[30] = (byte) ((byteRate >> 16) & 0xff);
        wavData[31] = (byte) ((byteRate >> 24) & 0xff);

        wavData[32] = (byte) blockAlign;  // BlockAlign
        wavData[33] = 0;

        wavData[34] = (byte) bitsPerSample;  // BitsPerSample
        wavData[35] = 0;

        // data sub-chunk
        wavData[36] = 'd';  // Subchunk2ID
        wavData[37] = 'a';
        wavData[38] = 't';
        wavData[39] = 'a';

        // Subchunk2Size = PCM 数据长度
        wavData[40] = (byte) (pcmDataLength & 0xff);
        wavData[41] = (byte) ((pcmDataLength >> 8) & 0xff);
        wavData[42] = (byte) ((pcmDataLength >> 16) & 0xff);
        wavData[43] = (byte) ((pcmDataLength >> 24) & 0xff);

        // 复制 PCM 数据
        System.arraycopy(pcmData, 0, wavData, 44, pcmDataLength);

        return wavData;
    }

}
