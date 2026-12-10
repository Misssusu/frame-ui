package com.shiwensoft.frame.aigc.support.audio;

import cn.hutool.cache.Cache;
import cn.hutool.cache.CacheUtil;
import com.shiwensoft.frame.aigc.dto.AiRealtimeTtsStartDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import lombok.Getter;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Sinks;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 火山引擎实时语音会话注册表。
 *
 * @author frame
 * @date 2026/6/20
 */
@Component
public class VolcengineRealtimeVoiceSessionRegistry {

	private final Cache<String, TtsSessionHolder> ttsSessions = CacheUtil.newLRUCache(1024);

	private final Cache<String, AsrSessionHolder> asrSessions = CacheUtil.newLRUCache(1024);

	public TtsSessionHolder createTts(String sessionId, AiModelEntity model, AiRealtimeTtsStartDTO request,
			Sinks.Many<ServerSentEvent<String>> sink) {
		TtsSessionHolder holder = new TtsSessionHolder(sessionId, model, request, sink);
		ttsSessions.put(sessionId, holder);
		return holder;
	}

	public Optional<TtsSessionHolder> getTts(String sessionId) {
		return Optional.ofNullable(ttsSessions.get(sessionId));
	}

	public void removeTts(String sessionId) {
		ttsSessions.remove(sessionId);
	}

	public AsrSessionHolder createAsr(String sessionId, AiModelEntity model, VolcengineSpeechWebSocketClient client,
			Sinks.Many<ServerSentEvent<String>> sink) {
		AsrSessionHolder holder = new AsrSessionHolder(sessionId, model, client, sink);
		asrSessions.put(sessionId, holder);
		return holder;
	}

	public Optional<AsrSessionHolder> getAsr(String sessionId) {
		return Optional.ofNullable(asrSessions.get(sessionId));
	}

	public void removeAsr(String sessionId) {
		asrSessions.remove(sessionId);
	}

	@Getter
	public static class TtsSessionHolder {

		private final String sessionId;

		private final AiModelEntity model;

		private final AiRealtimeTtsStartDTO request;

		private final Sinks.Many<ServerSentEvent<String>> sink;

		private final AtomicBoolean started = new AtomicBoolean(false);

		public TtsSessionHolder(String sessionId, AiModelEntity model, AiRealtimeTtsStartDTO request,
				Sinks.Many<ServerSentEvent<String>> sink) {
			this.sessionId = sessionId;
			this.model = model;
			this.request = request;
			this.sink = sink;
		}

	}

	@Getter
	public static class AsrSessionHolder {

		private final String sessionId;

		private final AiModelEntity model;

		private final VolcengineSpeechWebSocketClient client;

		private final Sinks.Many<ServerSentEvent<String>> sink;

		private final AtomicBoolean finished = new AtomicBoolean(false);

		/**
		 * 最近一次推送的中间识别文本，用于 text 事件去重，避免重复推送相同 partial 结果。
		 */
		private final AtomicReference<String> lastText = new AtomicReference<>("");

		/**
		 * 最近一次提交的 definite 最终文本，用于 completed 事件去重，避免同一句确定结果被重复提交。
		 */
		private final AtomicReference<String> lastCommittedText = new AtomicReference<>("");

		public AsrSessionHolder(String sessionId, AiModelEntity model, VolcengineSpeechWebSocketClient client,
				Sinks.Many<ServerSentEvent<String>> sink) {
			this.sessionId = sessionId;
			this.model = model;
			this.client = client;
			this.sink = sink;
		}

	}

}
