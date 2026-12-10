package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.dto.AiRealtimeAudioAppendDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeAudioSessionDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeTtsAppendDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeTtsStartDTO;
import com.shiwensoft.frame.aigc.dto.AiVoiceCompletionsDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;

/**
 * 火山引擎实时语音服务。
 *
 * @author frame
 * @date 2026/6/20
 */
public interface VolcengineRealtimeVoiceService {

	/**
	 * 开启实时语音识别（ASR）会话。立即与火山引擎建立 WebSocket 并发送 full client request，
	 * 随后异步接收识别结果。
	 * @param model 已解析的语音识别模型（含 API Key、resourceId 等）
	 * @return 会话信息，其中 sessionId 用于后续追加音频、订阅事件和停止
	 */
	AiRealtimeAudioSessionDTO startRealtimeAudioSession(AiModelEntity model);

	/**
	 * 追加一段音频分片到识别会话。音频为 base64 编码的 PCM，内部解码后以 gzip 压缩的
	 * audio-only 帧发送给火山引擎。
	 * @param sessionId 会话 ID
	 * @param request 音频分片请求，audio 字段不能为空
	 */
	void appendRealtimeAudioChunk(String sessionId, AiRealtimeAudioAppendDTO request);

	/**
	 * 订阅识别会话的 SSE 事件流。事件契约：{@code session}（会话就绪）、{@code text}（中间识别文本）、
	 * {@code completed}（definite 最终结果，含 text/transcript）、{@code done}（会话结束）、
	 * {@code recognition-error}（错误）。
	 * @param sessionId 会话 ID
	 * @return SSE 事件流；会话不存在时返回单个 recognition-error 事件
	 */
	Flux<ServerSentEvent<String>> subscribeRealtimeAudioEvents(String sessionId);

	/**
	 * 停止识别会话。幂等：通过 finished 标志保证仅发送一次末包（负序 audio-only 帧），
	 * 实际清理在接收线程结束时完成。
	 * @param sessionId 会话 ID
	 */
	void stopRealtimeAudioSession(String sessionId);

	/**
	 * 开启实时语音合成（TTS）会话。仅创建本地轻量会话，待 {@link #appendRealtimeTtsText} 收到
	 * 文本后才真正连接火山引擎（vendor 为一次性文本输入、流式音频输出）。
	 * @param model 已解析的语音合成模型
	 * @param request 合成参数（音色、语速等）
	 * @return 会话信息，其中 sessionId 用于后续追加文本、订阅事件和停止
	 */
	AiRealtimeAudioSessionDTO startRealtimeTtsSession(AiModelEntity model, AiRealtimeTtsStartDTO request);

	/**
	 * 追加待合成文本并触发一次性合成。每个会话仅允许触发一次，文本不能为空。
	 * 合成结果通过 SSE 异步推送。
	 * @param sessionId 会话 ID
	 * @param request 合成文本请求
	 */
	void appendRealtimeTtsText(String sessionId, AiRealtimeTtsAppendDTO request);

	/**
	 * 订阅合成会话的 SSE 事件流。事件契约：{@code session}（会话就绪）、{@code audio}（base64 PCM 分片）、
	 * {@code completed}（单句/会话完成）、{@code done}（会话结束）、{@code synthesis-error}（错误）。
	 * @param sessionId 会话 ID
	 * @return SSE 事件流；会话不存在时返回单个 synthesis-error 事件
	 */
	Flux<ServerSentEvent<String>> subscribeRealtimeTtsEvents(String sessionId);

	/**
	 * 停止合成会话。幂等：若合成尚未触发，则补发 done 并清理；若已触发，则由合成线程负责收尾。
	 * @param sessionId 会话 ID
	 */
	void stopRealtimeTtsSession(String sessionId);

	/**
	 * 一次性文本转语音，阻塞直到合成完成，返回完整 WAV 字节流（24kHz 单声道 16bit）。
	 * 用于非实时的语音合成接口。
	 * @param model 已解析的语音合成模型
	 * @param request 合成请求（含 input 文本、voice 音色、speed 语速）
	 * @return WAV 音频字节
	 */
	byte[] textToAudio(AiModelEntity model, AiVoiceCompletionsDTO request);

}
