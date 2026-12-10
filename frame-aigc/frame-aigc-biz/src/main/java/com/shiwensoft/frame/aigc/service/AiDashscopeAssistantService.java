package com.shiwensoft.frame.aigc.service;

import com.alibaba.dashscope.exception.NoApiKeyException;
import com.alibaba.dashscope.exception.UploadFileException;
import com.shiwensoft.frame.aigc.dto.AiRealtimeAudioAppendDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeAudioSessionDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeAudioStartDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeTtsAppendDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeTtsStartDTO;
import com.shiwensoft.frame.aigc.dto.AiImageCompletionsDTO;
import com.shiwensoft.frame.aigc.dto.AiVoiceCompletionsDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * 阿里云百炼AI特殊模型服务接口 集成阿里云通义系列模型的语音和多模态能力
 * <a href="https://bailian.console.aliyun.com/">百炼平台</a>
 *
 * @author frame
 * @date 2024/09/27
 */
public interface AiDashscopeAssistantService {

	/**
	 * 文件音频转文本。当前百炼实现不支持此入口；实时语音识别使用 startRealtimeAudioSession。
	 * @param fileData 音频文件的字节数组
	 * @param aiModelEntity AI模型配置实体，包含语音识别模型信息
	 * @return 识别出的文本内容
	 * @throws UnsupportedOperationException 当前实现不支持文件音频转文本
	 */
	String audioToText(byte[] fileData, AiModelEntity aiModelEntity);

	/**
	 * 创建实时语音识别会话
	 * @param request 会话创建请求
	 * @return 会话信息
	 */
	AiRealtimeAudioSessionDTO startRealtimeAudioSession(AiRealtimeAudioStartDTO request);

	/**
	 * 追加实时语音分片
	 * @param sessionId 会话ID
	 * @param request 音频分片
	 */
	void appendRealtimeAudioChunk(String sessionId, AiRealtimeAudioAppendDTO request);

	/**
	 * 订阅实时语音识别事件
	 * @param sessionId 会话ID
	 * @return SSE 事件流
	 */
	Flux<ServerSentEvent<String>> subscribeRealtimeAudioEvents(String sessionId);

	/**
	 * 结束实时语音识别会话
	 * @param sessionId 会话ID
	 */
	void stopRealtimeAudioSession(String sessionId);

	/**
	 * 创建实时语音合成会话
	 * @param request 会话创建请求
	 * @return 会话信息
	 */
	AiRealtimeAudioSessionDTO startRealtimeTtsSession(AiRealtimeTtsStartDTO request);

	/**
	 * 追加待合成文本分片
	 * @param sessionId 会话ID
	 * @param request 文本分片
	 */
	void appendRealtimeTtsText(String sessionId, AiRealtimeTtsAppendDTO request);

	/**
	 * 订阅实时语音合成事件
	 * @param sessionId 会话ID
	 * @return SSE 事件流
	 */
	Flux<ServerSentEvent<String>> subscribeRealtimeTtsEvents(String sessionId);

	/**
	 * 结束实时语音合成会话
	 * @param sessionId 会话ID
	 */
	void stopRealtimeTtsSession(String sessionId);

	/**
     * 使用 DashScope 基础 TTS 模型生成语音字节
     * @param aiModelEntity 已解析的模型配置
     * @param audioModelDTO 语音合成请求参数
     * @return WAV 音频字节数组
	 */
    byte[] textToAudio(AiModelEntity aiModelEntity, AiVoiceCompletionsDTO audioModelDTO);

	/**
	 * 多模态向量嵌入 将图像、音频等多模态内容转换为统一的向量表示，用于相似度检索和语义理解
	 * @param aiModelEntity 已解析的 DashScope 多模态向量模型配置
	 * @param base64 Base64编码的文件内容（图像、音频等）
	 * @param fileType 文件类型（image/png、audio/wav等）
	 * @return 多模态嵌入向量，用于向量数据库存储和检索
	 * @throws NoApiKeyException 未配置有效的API密钥时抛出
	 * @throws UploadFileException 文件上传或处理失败时抛出
	 */
	List<Double> multimodal(AiModelEntity aiModelEntity, String base64, String fileType) throws NoApiKeyException, UploadFileException;

	/**
	 * 使用 DashScope Qwen 图片模型同步生成或编辑图片。
	 * @param imageCompletionsDTO 图片生成请求参数
	 * @param aiModelEntity 已解析的 DashScope 图片模型配置
	 * @return 第三方返回的图片 URL 列表
	 */
	List<String> generateImages(AiImageCompletionsDTO imageCompletionsDTO, AiModelEntity aiModelEntity);

}
