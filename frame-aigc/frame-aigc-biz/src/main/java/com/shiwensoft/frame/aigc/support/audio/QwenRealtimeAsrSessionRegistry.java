package com.shiwensoft.frame.aigc.support.audio;

import cn.hutool.cache.Cache;
import cn.hutool.cache.CacheUtil;
import com.alibaba.dashscope.audio.omni.OmniRealtimeConversation;
import lombok.Getter;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Sinks;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 千问实时识别会话注册表
 *
 * @author frame
 * @date 2026/4/17
 */
@Component
public class QwenRealtimeAsrSessionRegistry {

	private final Cache<String, SessionHolder> sessions = CacheUtil.newLRUCache(1024);

	public SessionHolder create(String sessionId, OmniRealtimeConversation conversation,
			Sinks.Many<ServerSentEvent<String>> sink) {
		SessionHolder holder = new SessionHolder(sessionId, conversation, sink);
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

		private final OmniRealtimeConversation conversation;

		private final Sinks.Many<ServerSentEvent<String>> sink;

		private final AtomicBoolean finished = new AtomicBoolean(false);

		private final AtomicBoolean stopping = new AtomicBoolean(false);

		public SessionHolder(String sessionId, OmniRealtimeConversation conversation,
				Sinks.Many<ServerSentEvent<String>> sink) {
			this.sessionId = sessionId;
			this.conversation = conversation;
			this.sink = sink;
		}

	}

}
