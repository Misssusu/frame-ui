package com.shiwensoft.frame.aigc.support.audio;

import cn.hutool.cache.Cache;
import cn.hutool.cache.CacheUtil;
import com.alibaba.dashscope.audio.qwen_tts_realtime.QwenTtsRealtime;
import lombok.Getter;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Sinks;

import java.util.Optional;

/**
 * 千问实时语音合成会话注册表
 *
 * @author frame
 * @date 2026/6/20
 */
@Component
public class QwenRealtimeTtsSessionRegistry {

	private final Cache<String, SessionHolder> sessions = CacheUtil.newLRUCache(1024);

	public SessionHolder create(String sessionId, QwenTtsRealtime synthesizer,
			Sinks.Many<ServerSentEvent<String>> sink) {
		SessionHolder holder = new SessionHolder(sessionId, synthesizer, sink);
		sessions.put(sessionId, holder);
		return holder;
	}

	public Optional<SessionHolder> get(String sessionId) {
		return Optional.ofNullable(sessions.get(sessionId));
	}

	public void remove(String sessionId) {
		sessions.remove(sessionId);
	}

	@Getter
	public static class SessionHolder {

		private final String sessionId;

		private final QwenTtsRealtime synthesizer;

		private final Sinks.Many<ServerSentEvent<String>> sink;

		public SessionHolder(String sessionId, QwenTtsRealtime synthesizer,
				Sinks.Many<ServerSentEvent<String>> sink) {
			this.sessionId = sessionId;
			this.synthesizer = synthesizer;
			this.sink = sink;
		}

	}

}
