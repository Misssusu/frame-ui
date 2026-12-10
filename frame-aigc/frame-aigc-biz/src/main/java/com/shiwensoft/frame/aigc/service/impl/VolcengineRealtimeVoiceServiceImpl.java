package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.dto.AiRealtimeAudioAppendDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeAudioSessionDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeTtsAppendDTO;
import com.shiwensoft.frame.aigc.dto.AiRealtimeTtsStartDTO;
import com.shiwensoft.frame.aigc.dto.AiVoiceCompletionsDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.VolcengineRealtimeVoiceService;
import com.shiwensoft.frame.aigc.support.audio.VolcengineRealtimeVoiceSessionRegistry;
import com.shiwensoft.frame.aigc.support.audio.VolcengineSpeechProtocol;
import com.shiwensoft.frame.aigc.support.audio.VolcengineSpeechWebSocketClient;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * 火山引擎实时语音服务实现。
 *
 * @author frame
 * @date 2026/6/20
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VolcengineRealtimeVoiceServiceImpl implements VolcengineRealtimeVoiceService {

	private static final String TTS_ENDPOINT = "wss://openspeech.bytedance.com/api/v3/tts/unidirectional/stream";

	private static final String ASR_ENDPOINT = "wss://openspeech.bytedance.com/api/v3/sauc/bigmodel_async";

	private static final String DEFAULT_TTS_SPEAKER = "zh_female_gaolengyujie_uranus_bigtts";

	private static final String DEFAULT_ASR_RESOURCE_ID = "volc.seedasr.sauc.duration";

	private static final String EXT_KEY_API_KEY = "apiKey";

	private static final int TTS_SAMPLE_RATE = 24000;

	private static final int TTS_CHANNELS = 1;

	private static final int TTS_BITS_PER_SAMPLE = 16;

	private static final int ASR_SAMPLE_RATE = 16000;

	private static final double MIN_CLIENT_SPEECH_RATE = 0.5D;

	private static final double MAX_CLIENT_SPEECH_RATE = 2.0D;

	private static final int VOLCENGINE_SPEECH_RATE_SCALE = 100;

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

	private static final Duration RECEIVE_TIMEOUT = Duration.ofSeconds(60);

	/**
	 * ASR 接收循环的轮询粒度。用较短粒度轮询，使 stop 设置 finished 后能在该窗口内及时退出，
	 * 而非等满 {@link #RECEIVE_TIMEOUT}。未结束时仍持续等待，不改变原有等待语义。
	 */
	private static final Duration ASR_POLL_INTERVAL = Duration.ofSeconds(2);

	private final VolcengineRealtimeVoiceSessionRegistry sessionRegistry;

	@Override
	public AiRealtimeAudioSessionDTO startRealtimeAudioSession(AiModelEntity model) {
		validateApiKey(model);
		String sessionId = IdUtil.fastSimpleUUID();
		Sinks.Many<ServerSentEvent<String>> sink = Sinks.many().replay().limit(32);
		VolcengineSpeechWebSocketClient client = new VolcengineSpeechWebSocketClient(
				URI.create(resolveAsrEndpoint(model)), buildAsrHeaders(model), CONNECT_TIMEOUT);

		try {
			client.connect();
			client.send(VolcengineSpeechProtocol.encodeFullClientRequest(buildAsrRequestJson()));
			sessionRegistry.createAsr(sessionId, model, client, sink);
			sink.tryEmitNext(buildRealtimeEvent("session", Map.of("sessionId", sessionId)));
			CompletableFuture.runAsync(() -> receiveAsr(sessionId));
		}
		catch (Exception e) {
			client.close();
			sessionRegistry.removeAsr(sessionId);
			throw new IllegalStateException("火山实时语音识别会话创建失败", e);
		}

		return AiRealtimeAudioSessionDTO.builder()
				.sessionId(sessionId)
				.modelName(model.getModelName())
				.provider(model.getProvider())
				.realtime(Boolean.TRUE)
				.build();
	}

	@Override
	public void appendRealtimeAudioChunk(String sessionId, AiRealtimeAudioAppendDTO request) {
		VolcengineRealtimeVoiceSessionRegistry.AsrSessionHolder holder = sessionRegistry.getAsr(sessionId)
				.orElseThrow(() -> new IllegalStateException("实时语音识别会话不存在"));
		if (StrUtil.isBlank(request.getAudio())) {
			throw new IllegalArgumentException("音频分片不能为空");
		}
		holder.getClient().send(VolcengineSpeechProtocol.encodeAudioOnlyRequest(Base64.decode(request.getAudio()), false));
	}

	@Override
	public Flux<ServerSentEvent<String>> subscribeRealtimeAudioEvents(String sessionId) {
		return sessionRegistry.getAsr(sessionId)
				.map(holder -> holder.getSink().asFlux())
				.orElseGet(() -> Flux.just(buildRealtimeEvent("recognition-error", Map.of("message", "实时语音识别会话不存在"))));
	}

	@Override
	public void stopRealtimeAudioSession(String sessionId) {
		Optional<VolcengineRealtimeVoiceSessionRegistry.AsrSessionHolder> holderOptional = sessionRegistry.getAsr(sessionId);
		if (holderOptional.isEmpty()) {
			return;
		}
		VolcengineRealtimeVoiceSessionRegistry.AsrSessionHolder holder = holderOptional.get();
		if (holder.getFinished().compareAndSet(false, true)) {
			holder.getClient().send(VolcengineSpeechProtocol.encodeAudioOnlyRequest(new byte[0], true));
		}
	}

	@Override
	public AiRealtimeAudioSessionDTO startRealtimeTtsSession(AiModelEntity model, AiRealtimeTtsStartDTO request) {
		validateApiKey(model);
		String sessionId = IdUtil.fastSimpleUUID();
		Sinks.Many<ServerSentEvent<String>> sink = Sinks.many().replay().limit(32);
		sessionRegistry.createTts(sessionId, model, request, sink);
		sink.tryEmitNext(buildRealtimeEvent("session", Map.of("sessionId", sessionId)));

		return AiRealtimeAudioSessionDTO.builder()
				.sessionId(sessionId)
				.modelName(model.getModelName())
				.provider(model.getProvider())
				.realtime(Boolean.TRUE)
				.build();
	}

	@Override
	public void appendRealtimeTtsText(String sessionId, AiRealtimeTtsAppendDTO request) {
		VolcengineRealtimeVoiceSessionRegistry.TtsSessionHolder holder = sessionRegistry.getTts(sessionId)
				.orElseThrow(() -> new IllegalStateException("实时语音合成会话不存在"));
		if (StrUtil.isBlank(request.getText())) {
			throw new IllegalArgumentException("合成文本不能为空");
		}
		if (!holder.getStarted().compareAndSet(false, true)) {
			throw new IllegalStateException("实时语音合成会话已开始");
		}
		CompletableFuture.runAsync(() -> synthesizeToSink(holder, request.getText()));
	}

	@Override
	public Flux<ServerSentEvent<String>> subscribeRealtimeTtsEvents(String sessionId) {
		return sessionRegistry.getTts(sessionId)
				.map(holder -> holder.getSink().asFlux())
				.orElseGet(() -> Flux.just(buildRealtimeEvent("synthesis-error", Map.of("message", "实时语音合成会话不存在"))));
	}

	@Override
	public void stopRealtimeTtsSession(String sessionId) {
		Optional<VolcengineRealtimeVoiceSessionRegistry.TtsSessionHolder> holder = sessionRegistry.getTts(sessionId);
		if (holder.isEmpty() || holder.get().getStarted().get()) {
			return;
		}
		holder.get().getSink().tryEmitNext(buildRealtimeEvent("done", Map.of("sessionId", sessionId)));
		holder.get().getSink().tryEmitComplete();
		sessionRegistry.removeTts(sessionId);
	}

	@Override
	@SneakyThrows
	public byte[] textToAudio(AiModelEntity model, AiVoiceCompletionsDTO request) {
		validateApiKey(model);
		if (StrUtil.isBlank(request.getInput())) {
			throw new CheckedException("合成文本不能为空");
		}
		ByteArrayOutputStream pcmBuffer = new ByteArrayOutputStream();
		synthesizePcm(model, request.getInput(), request.getVoice(), mapSpeedToSpeechRate(request.getSpeed()),
				pcmBuffer::writeBytes);
		byte[] pcmBytes = pcmBuffer.toByteArray();
		if (pcmBytes.length == 0) {
			throw new CheckedException("火山语音合成未返回音频数据");
		}
		return convertPcmToWav(pcmBytes, TTS_SAMPLE_RATE, TTS_CHANNELS, TTS_BITS_PER_SAMPLE);
	}

	private void receiveAsr(String sessionId) {
		Optional<VolcengineRealtimeVoiceSessionRegistry.AsrSessionHolder> holderOptional = sessionRegistry.getAsr(sessionId);
		if (holderOptional.isEmpty()) {
			return;
		}

		VolcengineRealtimeVoiceSessionRegistry.AsrSessionHolder holder = holderOptional.get();
		try {
			while (true) {
				Optional<VolcengineSpeechProtocol.Message> messageOptional = holder.getClient().receive(ASR_POLL_INTERVAL);
				if (messageOptional.isEmpty()) {
					if (holder.getFinished().get()) {
						break;
					}
					continue;
				}
				VolcengineSpeechProtocol.Message message = messageOptional.get();
				if (message.type() == VolcengineSpeechProtocol.MessageType.ERROR) {
					throw new IllegalStateException(message.payloadText());
				}
				if (message.type() == VolcengineSpeechProtocol.MessageType.FULL_SERVER_RESPONSE) {
					handleAsrPayload(holder, message.payloadText());
					if (message.lastPacket()) {
						break;
					}
				}
			}
			holder.getSink().tryEmitNext(buildRealtimeEvent("done", Map.of("sessionId", sessionId)));
		}
		catch (Exception e) {
			log.warn("火山实时语音识别失败, sessionId={}", sessionId, e);
			holder.getSink().tryEmitNext(buildRealtimeEvent("recognition-error",
					Map.of("message", StrUtil.blankToDefault(e.getMessage(), "火山实时语音识别失败"))));
		}
		finally {
			holder.getSink().tryEmitComplete();
			holder.getClient().close();
			sessionRegistry.removeAsr(sessionId);
		}
	}

	private void synthesizeToSink(VolcengineRealtimeVoiceSessionRegistry.TtsSessionHolder holder, String text) {
		try {
			synthesizePcm(holder.getModel(), text, holder.getRequest().getVoice(),
					mapSpeechRateToSpeechRate(holder.getRequest().getSpeechRate()), bytes -> holder.getSink()
							.tryEmitNext(buildRealtimeEvent("audio", Map.of(
									"audio", Base64.encode(bytes),
									"format", "pcm",
									"sampleRate", TTS_SAMPLE_RATE,
									"channels", TTS_CHANNELS,
									"bitsPerSample", TTS_BITS_PER_SAMPLE))));
			holder.getSink().tryEmitNext(buildRealtimeEvent("completed", Map.of("sessionId", holder.getSessionId())));
			holder.getSink().tryEmitNext(buildRealtimeEvent("done", Map.of("sessionId", holder.getSessionId())));
		}
		catch (Exception e) {
			log.warn("火山实时语音合成失败, sessionId={}", holder.getSessionId(), e);
			holder.getSink().tryEmitNext(buildRealtimeEvent("synthesis-error",
					Map.of("message", StrUtil.blankToDefault(e.getMessage(), "火山实时语音合成失败"))));
		}
		finally {
			holder.getSink().tryEmitComplete();
			sessionRegistry.removeTts(holder.getSessionId());
		}
	}

	private void synthesizePcm(AiModelEntity model, String text, String voice, Integer speechRate,
			Consumer<byte[]> audioConsumer) {
		VolcengineSpeechWebSocketClient client = new VolcengineSpeechWebSocketClient(URI.create(resolveTtsEndpoint(model)),
				buildTtsHeaders(model), CONNECT_TIMEOUT);
		try {
			client.connect();
			client.send(VolcengineSpeechProtocol.encodeFullClientRequest(buildTtsRequestJson(model, text, voice, speechRate)));
			while (true) {
				VolcengineSpeechProtocol.Message message = client.receive(RECEIVE_TIMEOUT)
						.orElseThrow(() -> new CheckedException("火山语音合成响应超时"));
				if (message.type() == VolcengineSpeechProtocol.MessageType.AUDIO_ONLY_SERVER && message.payload().length > 0) {
					audioConsumer.accept(message.payload());
					continue;
				}
				if (message.type() == VolcengineSpeechProtocol.MessageType.ERROR) {
					throw new CheckedException("火山语音合成失败：" + message.payloadText());
				}
				if (message.type() == VolcengineSpeechProtocol.MessageType.FULL_SERVER_RESPONSE
						&& isSessionFinished(message)) {
					break;
				}
			}
		}
		finally {
			client.close();
		}
	}

	private void handleAsrPayload(VolcengineRealtimeVoiceSessionRegistry.AsrSessionHolder holder, String payload) {
		if (StrUtil.isBlank(payload) || !JSONUtil.isTypeJSON(payload)) {
			return;
		}
		JSONObject root = JSONUtil.parseObj(payload);
		for (JSONObject result : extractAsrResults(root.get("result"))) {
			String text = StrUtil.blankToDefault(result.getStr("text"), StrUtil.EMPTY);
			if (StrUtil.isNotBlank(text) && !StrUtil.equals(text, holder.getLastText().get())) {
				holder.getLastText().set(text);
				holder.getSink().tryEmitNext(buildRealtimeEvent("text", Map.of("text", text)));
			}
			emitDefiniteUtterances(holder, result.getJSONArray("utterances"));
		}
	}

	private void emitDefiniteUtterances(VolcengineRealtimeVoiceSessionRegistry.AsrSessionHolder holder,
			JSONArray utterances) {
		if (utterances == null || utterances.isEmpty()) {
			return;
		}
		for (Object item : utterances) {
			JSONObject utterance = JSONUtil.parseObj(item);
			if (!Boolean.TRUE.equals(utterance.getBool("definite"))) {
				continue;
			}
			String text = StrUtil.blankToDefault(utterance.getStr("text"), StrUtil.EMPTY);
			if (StrUtil.isBlank(text) || StrUtil.equals(text, holder.getLastCommittedText().get())) {
				continue;
			}
			holder.getLastCommittedText().set(text);
			holder.getSink().tryEmitNext(buildRealtimeEvent("completed", Map.of("text", text, "transcript", text)));
		}
	}

	private List<JSONObject> extractAsrResults(Object resultRaw) {
		List<JSONObject> results = new ArrayList<>();
		if (resultRaw instanceof JSONArray array) {
			for (Object item : array) {
				results.add(JSONUtil.parseObj(item));
			}
			return results;
		}
		if (resultRaw instanceof JSONObject object) {
			results.add(object);
		}
		return results;
	}

	private String buildTtsRequestJson(AiModelEntity model, String text, String voice, Integer speechRate) {
		JSONObject audioParams = new JSONObject();
		audioParams.set("format", "pcm");
		audioParams.set("sample_rate", TTS_SAMPLE_RATE);
		audioParams.set("enable_subtitle", false);
		if (speechRate != null) {
			audioParams.set("speech_rate", speechRate);
		}

		JSONObject reqParams = new JSONObject();
		reqParams.set("speaker", resolveTtsVoice(model, voice));
		reqParams.set("text", text);
		reqParams.set("audio_params", audioParams);

		JSONObject request = new JSONObject();
		request.set("req_params", reqParams);
		return request.toString();
	}

	private String buildAsrRequestJson() {
		JSONObject user = new JSONObject();
		user.set("uid", "frame");

		JSONObject audio = new JSONObject();
		audio.set("format", "pcm");
		audio.set("rate", ASR_SAMPLE_RATE);
		audio.set("bits", 16);
		audio.set("channel", 1);

		JSONObject request = new JSONObject();
		request.set("model_name", "bigmodel");
		request.set("enable_itn", true);
		request.set("enable_punc", true);
		request.set("show_utterances", true);
		request.set("enable_nonstream", true);

		JSONObject body = new JSONObject();
		body.set("user", user);
		body.set("audio", audio);
		body.set("request", request);
		return body.toString();
	}

	private Map<String, String> buildTtsHeaders(AiModelEntity model) {
		String requestId = IdUtil.fastSimpleUUID();
		return Map.of(
				"X-Api-Key", resolveSpeechApiKey(model),
				"X-Api-Resource-Id", ModelSupportEnums.ARK_DOUBAO_TTS_2_0.getCode(),
				"X-Api-Request-Id", requestId,
				"X-Api-Connect-Id", requestId,
				"X-Control-Require-Usage-Tokens-Return", "*");
	}

	private Map<String, String> buildAsrHeaders(AiModelEntity model) {
		String requestId = IdUtil.fastSimpleUUID();
		return Map.of(
				"X-Api-Key", resolveSpeechApiKey(model),
				"X-Api-Resource-Id", resolveAsrResourceId(model),
				"X-Api-Request-Id", requestId,
				"X-Api-Connect-Id", requestId,
				"X-Api-Sequence", "-1");
	}

	private String resolveTtsVoice(AiModelEntity model, String requestedVoice) {
		if (StrUtil.isNotBlank(requestedVoice)) {
			return requestedVoice;
		}
		JSONObject ext = parseExt(model);
		return StrUtil.blankToDefault(ext.getStr("timbre"), DEFAULT_TTS_SPEAKER);
	}

	private String resolveAsrResourceId(AiModelEntity model) {
		JSONObject ext = parseExt(model);
		String resourceId = ext.getStr("resourceId");
		if (StrUtil.isNotBlank(resourceId)) {
			return resourceId;
		}
		if (StrUtil.startWith(model.getModelName(), "volc.")) {
			return model.getModelName();
		}
		return DEFAULT_ASR_RESOURCE_ID;
	}

	private String resolveSpeechApiKey(AiModelEntity model) {
		return StrUtil.trim(parseExt(model).getStr(EXT_KEY_API_KEY));
	}

	private String resolveTtsEndpoint(AiModelEntity model) {
		return StrUtil.startWithIgnoreCase(model.getBaseUrl(), "ws") ? model.getBaseUrl() : TTS_ENDPOINT;
	}

	private String resolveAsrEndpoint(AiModelEntity model) {
		return StrUtil.startWithIgnoreCase(model.getBaseUrl(), "ws") ? model.getBaseUrl() : ASR_ENDPOINT;
	}

	private JSONObject parseExt(AiModelEntity model) {
		if (model == null || StrUtil.isBlank(model.getExtData()) || !JSONUtil.isTypeJSON(model.getExtData())) {
			return new JSONObject();
		}
		return JSONUtil.parseObj(model.getExtData());
	}

	private Integer mapSpeechRateToSpeechRate(Float speechRate) {
		if (speechRate == null || !Float.isFinite(speechRate)) {
			return null;
		}
		return mapSpeedToSpeechRate(speechRate);
	}

	/**
	 * 将前端 0.5~2.0 的倍速映射到火山引擎 audio_params.speech_rate。火山 speech_rate
	 * 以正常语速为 0，取值范围 [-50, 100]，故 1.0 倍 -> 0，0.5 倍 -> -50，2.0 倍 -> 100。
	 * speed<=0 视为未设置。
	 * @param speed 前端倍速
	 * @return 火山 speech_rate，未设置时返回 null
	 */
	private Integer mapSpeedToSpeechRate(double speed) {
		if (speed <= 0 || !Double.isFinite(speed)) {
			return null;
		}
		double normalized = Math.max(MIN_CLIENT_SPEECH_RATE, Math.min(MAX_CLIENT_SPEECH_RATE, speed));
		return (int) Math.round((normalized - 1.0D) * VOLCENGINE_SPEECH_RATE_SCALE);
	}

	private boolean isSessionFinished(VolcengineSpeechProtocol.Message message) {
		if (message.sessionFinished()) {
			return true;
		}
		String lowerPayload = StrUtil.blankToDefault(message.payloadText(), StrUtil.EMPTY).toLowerCase();
		return lowerPayload.contains("sessionfinished") || lowerPayload.contains("session_finished");
	}

	private void validateApiKey(AiModelEntity model) {
		if (Objects.isNull(model) || StrUtil.isBlank(resolveSpeechApiKey(model))) {
			throw new IllegalStateException("火山引擎语音 API Key 未配置");
		}
	}

	private ServerSentEvent<String> buildRealtimeEvent(String event, Map<String, Object> payload) {
		return ServerSentEvent.<String>builder()
				.event(event)
				.data(JSONUtil.toJsonStr(payload))
				.build();
	}

	private byte[] convertPcmToWav(byte[] pcmData, int sampleRate, int channels, int bitsPerSample) {
		int byteRate = sampleRate * channels * bitsPerSample / 8;
		int blockAlign = channels * bitsPerSample / 8;

		ByteBuffer header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
		header.put("RIFF".getBytes(StandardCharsets.US_ASCII));
		header.putInt(36 + pcmData.length);
		header.put("WAVE".getBytes(StandardCharsets.US_ASCII));
		header.put("fmt ".getBytes(StandardCharsets.US_ASCII));
		header.putInt(16);
		header.putShort((short) 1);
		header.putShort((short) channels);
		header.putInt(sampleRate);
		header.putInt(byteRate);
		header.putShort((short) blockAlign);
		header.putShort((short) bitsPerSample);
		header.put("data".getBytes(StandardCharsets.US_ASCII));
		header.putInt(pcmData.length);

		byte[] wav = new byte[44 + pcmData.length];
		System.arraycopy(header.array(), 0, wav, 0, 44);
		System.arraycopy(pcmData, 0, wav, 44, pcmData.length);
		return wav;
	}

}
