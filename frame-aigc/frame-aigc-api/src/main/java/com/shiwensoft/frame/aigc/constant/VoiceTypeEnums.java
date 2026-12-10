package com.shiwensoft.frame.aigc.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 语音模型用途枚举。
 *
 * @author frame
 * @date 2026/06/18
 */
@Getter
@RequiredArgsConstructor
public enum VoiceTypeEnums {

    /**
     * 文本转语音。
     */
    TEXT_TO_SPEECH(0, "语音合成"),

    /**
     * 语音转文本。
     */
    SPEECH_TO_TEXT(1, "语音识别");

    private final int type;

    private final String desc;

}
