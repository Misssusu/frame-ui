package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.dto.*;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.service.annotation.PostExchange;

/**
 * Siliconflow AI特殊模型服务接口 集成Siliconflow平台的语音处理、重排等能力
 * <a href="https://cloud.siliconflow.cn/">Siliconflow官网</a>
 *
 * @author frame
 * @date 2024/09/27
 */
public interface AiAssistantSiliconflowService {

	/**
	 * 语音转文本 将音频文件转换为文本内容，支持多种语言识别
	 * @param file 音频文件，支持mp3、wav等格式
	 * @param model 使用的语音识别模型名称
	 * @return 返回识别后的文本内容
	 */
	@PostExchange(value = "/audio/transcriptions")
	String audioToText(@RequestPart MultipartFile file, @RequestParam String model);

	/**
	 * 文本重排序 对检索结果进行重新排序，提高相关性排名的准确度
	 * @param request 重排序请求对象，包含查询语句和待排序的文档列表
	 * @return 返回重新排序后的结果，包含相关性分数
	 */
	@PostExchange(value = "/rerank")
	RerankerModelDTO.RerankerModelResponse rerank(@RequestBody RerankerModelDTO.RerankerModelRequest request);

	/**
	 * 文本转语音 将文本内容转换为语音音频文件
	 * @param audioModelDTO 语音合成配置对象，包含文本内容、语音风格、语速等参数
	 * @return 返回生成的音频资源文件
	 */
	@PostExchange(value = "/audio/speech")
	Resource textToAudio(@RequestBody AiVoiceCompletionsDTO audioModelDTO);

}
