package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.dto.AiVoiceCompletionsDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;

/**
 * DeepSeek 独立语音接口，使用已合并的厂商凭据调用文件识别及语音合成。 模型名称仅用于平台配置，不传给厂商 API。
 */
public interface DeepSeekVoiceService {

	/**
	 * 同步识别 WAV 录音，不创建实时语音会话。
	 * @param model 已解析的非空模型，包含厂商 API Key 和可选 Base URL
	 * @param wav 非空 WAV 录音，长度大于 44 字节且不超过 8 MiB
	 * @return 厂商原始 JSON，包含非空 text 字段；响应不超过 1 MiB
	 * @throws IllegalArgumentException 录音大小不合法或缺少 API Key
	 * @throws IllegalStateException 网络请求失败、响应超限或未返回有效文本
	 */
	String transcribe(AiModelEntity model, byte[] wav);

	/**
	 * 同步合成完整 WAV，最多接收 16 MiB；网络调用最长 120 秒。
	 * @param model 已解析的非空模型，包含厂商凭据及可选 extData.timbre
	 * @param input 非空合成参数，文本去除首尾空白后为 1 至 500 字符；音色可选 stella 或 tide， 未指定时使用模型配置，再回退到
	 * stella；不使用速度及增益参数
	 * @return 非空 WAV 音频字节
	 * @throws IllegalArgumentException 文本、音色不合法或缺少 API Key
	 * @throws IllegalStateException 网络请求失败、响应超限或未返回有效 WAV
	 */
	byte[] synthesize(AiModelEntity model, AiVoiceCompletionsDTO input);

}
