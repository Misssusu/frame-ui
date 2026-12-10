package com.shiwensoft.frame.aigc.support.audio;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.constant.VoiceTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;

import java.util.Objects;

/**
 * 实时语音识别能力判定。
 * <p>
 * 只有后端已有实时识别实现、模型已启用且明确声明流式 ASR 能力时才对 PigWork 发布。
 *
 * @author frame
 * @date 2026/08/29
 */
public final class RealtimeSpeechRecognitionCapabilities {

    public static final int PCM_SAMPLE_RATE = 16000;

    public static final String PCM_ENCODING = "pcm_s16le";

    private static final String EXT_KEY_VOICE_TYPE = "voiceType";

    private static final String EXT_KEY_STREAM = "stream";

    private RealtimeSpeechRecognitionCapabilities() {
    }

    /**
     * 判断模型能否通过当前 PIGX 实时语音识别链路执行。
     *
     * @param model 模型配置
     * @return true 表示可执行流式语音识别
     */
    public static boolean supports(AiModelEntity model) {
        if (Objects.isNull(model)
                || !YesNoEnum.YES.getCode().equals(model.getEnabled())
                || !ModelTypeEnums.VOICE.getType().equals(model.getModelType())
                || StrUtil.isBlank(model.getExtData())
                || !JSONUtil.isTypeJSON(model.getExtData())) {
            return false;
        }
        JSONObject extData = JSONUtil.parseObj(model.getExtData());
        if (!Objects.equals(extData.getInt(EXT_KEY_VOICE_TYPE), VoiceTypeEnums.SPEECH_TO_TEXT.getType())
                || !Boolean.TRUE.equals(extData.getBool(EXT_KEY_STREAM))) {
            return false;
        }
        return matches(model, ModelSupportEnums.ALIYUN_QWEN3_ASR_FLASH_REALTIME)
                || matches(model, ModelSupportEnums.ARK_DOUBAO_ASR_BIGMODEL_ASYNC);
    }

    private static boolean matches(AiModelEntity model, ModelSupportEnums supported) {
        return StrUtil.equalsIgnoreCase(model.getProvider(), supported.getProvider())
                && StrUtil.equalsIgnoreCase(model.getModelName(), supported.getCode());
    }

}
