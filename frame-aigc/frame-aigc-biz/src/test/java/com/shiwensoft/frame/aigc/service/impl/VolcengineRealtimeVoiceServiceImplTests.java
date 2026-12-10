package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.support.audio.VolcengineRealtimeVoiceSessionRegistry;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * {@link VolcengineRealtimeVoiceServiceImpl} 单元测试。
 *
 * @author frame
 * @date 2026/06/20
 */
class VolcengineRealtimeVoiceServiceImplTests {

	private final VolcengineRealtimeVoiceServiceImpl service = new VolcengineRealtimeVoiceServiceImpl(
			new VolcengineRealtimeVoiceSessionRegistry());

	@Test
	void stopRealtimeAudioSessionIsIdempotentWhenTheSessionAlreadyEnded() {
		assertThatCode(() -> service.stopRealtimeAudioSession("missing-session")).doesNotThrowAnyException();
	}

	@Test
	void mapClientSpeechRateToVolcengineSpeechRate() throws Exception {
		assertThat(invokeMapSpeedToSpeechRate(0.5D)).isEqualTo(-50);
		assertThat(invokeMapSpeedToSpeechRate(1.0D)).isEqualTo(0);
		assertThat(invokeMapSpeedToSpeechRate(1.5D)).isEqualTo(50);
		assertThat(invokeMapSpeedToSpeechRate(2.0D)).isEqualTo(100);
		assertThat(invokeMapSpeedToSpeechRate(3.0D)).isEqualTo(100);
		assertThat(invokeMapSpeedToSpeechRate(Double.NaN)).isNull();
	}

	@Test
	void buildTtsRequestJsonUsesVolcengineSpeechRateField() throws Exception {
		AiModelEntity model = new AiModelEntity();
		model.setExtData("{\"timbre\":\"zh_female_gaolengyujie_uranus_bigtts\"}");

		JSONObject request = JSONUtil.parseObj(invokeBuildTtsRequestJson(model, "你好", null, 50));
		JSONObject reqParams = request.getJSONObject("req_params");
		JSONObject audioParams = reqParams.getJSONObject("audio_params");

		assertThat(reqParams.getStr("speaker")).isEqualTo("zh_female_gaolengyujie_uranus_bigtts");
		assertThat(reqParams.getStr("text")).isEqualTo("你好");
		assertThat(audioParams.getStr("format")).isEqualTo("pcm");
		assertThat(audioParams.getInt("sample_rate")).isEqualTo(24000);
		assertThat(audioParams.getBool("enable_subtitle")).isFalse();
		assertThat(audioParams.getInt("speech_rate")).isEqualTo(50);
	}

	@Test
	void buildTtsRequestJsonOmitsSpeechRateWhenClientDoesNotPassIt() throws Exception {
		JSONObject request = JSONUtil.parseObj(invokeBuildTtsRequestJson(new AiModelEntity(), "你好", null, null));
		JSONObject reqParams = request.getJSONObject("req_params");
		JSONObject audioParams = reqParams.getJSONObject("audio_params");

		assertThat(reqParams.getStr("speaker")).isEqualTo("zh_female_gaolengyujie_uranus_bigtts");
		assertThat(audioParams.getStr("format")).isEqualTo("pcm");
		assertThat(audioParams.getInt("sample_rate")).isEqualTo(24000);
		assertThat(audioParams.getBool("enable_subtitle")).isFalse();
		assertThat(audioParams.containsKey("speech_rate")).isFalse();
	}

	@Test
	void buildTtsHeadersUsesModelExtDataApiKey() throws Exception {
		AiModelEntity model = new AiModelEntity();
		model.setApiKey("provider-api-key");
		model.setExtData("{\"apiKey\":\"voice-api-key\"}");

		Map<String, String> headers = invokeBuildHeaders("buildTtsHeaders", model);

		assertThat(headers.get("X-Api-Key")).isEqualTo("voice-api-key");
		assertThat(headers).doesNotContainKeys("X-Api-App-Id", "X-Api-App-Key", "X-Api-Access-Key");
	}

	@Test
	void buildAsrHeadersUsesModelExtDataApiKey() throws Exception {
		AiModelEntity model = new AiModelEntity();
		model.setApiKey("provider-api-key");
		model.setExtData("{\"apiKey\":\"voice-api-key\",\"resourceId\":\"volc.seedasr.sauc.duration\"}");

		Map<String, String> headers = invokeBuildHeaders("buildAsrHeaders", model);

		assertThat(headers.get("X-Api-Key")).isEqualTo("voice-api-key");
		assertThat(headers.get("X-Api-Resource-Id")).isEqualTo("volc.seedasr.sauc.duration");
		assertThat(headers).doesNotContainKeys("X-Api-App-Id", "X-Api-App-Key", "X-Api-Access-Key");
	}

	private Integer invokeMapSpeedToSpeechRate(double speed) throws Exception {
		Method method = VolcengineRealtimeVoiceServiceImpl.class.getDeclaredMethod("mapSpeedToSpeechRate", double.class);
		method.setAccessible(true);
		return (Integer) method.invoke(service, speed);
	}

	private String invokeBuildTtsRequestJson(AiModelEntity model, String text, String voice, Integer speechRate)
			throws Exception {
		Method method = VolcengineRealtimeVoiceServiceImpl.class.getDeclaredMethod("buildTtsRequestJson",
				AiModelEntity.class, String.class, String.class, Integer.class);
		method.setAccessible(true);
		return (String) method.invoke(service, model, text, voice, speechRate);
	}

	@SuppressWarnings("unchecked")
	private Map<String, String> invokeBuildHeaders(String methodName, AiModelEntity model) throws Exception {
		Method method = VolcengineRealtimeVoiceServiceImpl.class.getDeclaredMethod(methodName, AiModelEntity.class);
		method.setAccessible(true);
		return (Map<String, String>) method.invoke(service, model);
	}

}
