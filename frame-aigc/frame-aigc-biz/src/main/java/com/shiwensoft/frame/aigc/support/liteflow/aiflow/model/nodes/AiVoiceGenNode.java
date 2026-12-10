package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes;

import lombok.Data;

/**
 * AI 语音生成节点参数配置
 * <p>
 * 用于在工作流中执行文本转语音(TTS)操作
 * input 从节点的 inputParams 中获取
 *
 * @author frame
 * @date 2025/12/26
 */
@Data
public class AiVoiceGenNode {

	/**
	 * 语音合成模型名称
	 */
	private String model;

	/**
	 * 语音音色
	 * 选择的语音音色/发音人标识
	 */
	private String voice;

	/**
	 * 语速
	 * 语音播放的速度倍率，1.0为正常速度，范围0.5-2.0
	 */
	private Double speed;

	/**
	 * 音量增益
	 * 语音输出的音量增益值，用于调节音量大小，范围-10到10
	 */
	private Integer gain;

}
