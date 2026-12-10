package com.shiwensoft.frame.aigc.service.impl;

import com.alibaba.dashscope.embeddings.MultiModalEmbeddingItemBase;
import com.alibaba.dashscope.embeddings.MultiModalEmbeddingItemText;
import com.alibaba.dashscope.embeddings.MultiModalEmbeddingParam;
import com.google.gson.JsonObject;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class AiDashscopeAssistantServiceImplTests {

	@Test
	void realtimeAudioTimeoutStopsTheSessionAfterThirtySeconds() {
		AtomicReference<String> stoppedSession = new AtomicReference<>();

		AiDashscopeAssistantServiceImpl.scheduleRealtimeAudioTimeout("session-1", Runnable::run,
				stoppedSession::set);

		assertThat(AiDashscopeAssistantServiceImpl.REALTIME_AUDIO_MAX_DURATION_SECONDS).isEqualTo(30L);
		assertThat(stoppedSession.get()).isEqualTo("session-1");
	}

	@Test
	void buildMultimodalEmbeddingParamIncludesDimensionWhenConfigured() {
		AiModelEntity model = aliyunEmbeddingModel(1024);
		List<MultiModalEmbeddingItemBase> items = List.of(new MultiModalEmbeddingItemText("衣服的质量杠杠的"));

		MultiModalEmbeddingParam param = AiDashscopeAssistantServiceImpl.buildMultimodalEmbeddingParam(model, items);

		JsonObject body = param.getHttpBody();
		assertThat(body.get("model").getAsString()).isEqualTo("qwen3-vl-embedding");
		assertThat(body.getAsJsonObject("parameters").get("dimension").getAsInt()).isEqualTo(1024);
	}

	@Test
	void buildMultimodalEmbeddingParamOmitsDimensionWhenMissing() {
		AiModelEntity model = aliyunEmbeddingModel(null);
		List<MultiModalEmbeddingItemBase> items = List.of(new MultiModalEmbeddingItemText("衣服的质量杠杠的"));

		MultiModalEmbeddingParam param = AiDashscopeAssistantServiceImpl.buildMultimodalEmbeddingParam(model, items);

		JsonObject body = param.getHttpBody();
		assertThat(body.get("model").getAsString()).isEqualTo("qwen3-vl-embedding");
		assertThat(body.has("parameters")).isFalse();
	}

	private AiModelEntity aliyunEmbeddingModel(Integer dimensions) {
		AiModelEntity model = new AiModelEntity();
		model.setApiKey("dashscope-key");
		model.setModelName("qwen3-vl-embedding");
		model.setDimensions(dimensions);
		return model;
	}

}
