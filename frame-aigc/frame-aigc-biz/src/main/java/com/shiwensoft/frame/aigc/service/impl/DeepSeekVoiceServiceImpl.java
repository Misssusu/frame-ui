package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.dto.AiVoiceCompletionsDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.DeepSeekVoiceService;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;

/**
 * DeepSeek 独立语音工具。deepseek-asr / deepseek-tts 仅为内部配置标识，接口不接收 model。
 */
@Service
public class DeepSeekVoiceServiceImpl implements DeepSeekVoiceService {

	// 500 字符合成结果最多接收 16 MiB，约 349 秒的 24 kHz 单声道 PCM。
	private static final int MAX_TTS_RESPONSE_BYTES = 16 * 1024 * 1024;

	// 120 秒录音的识别文本响应最多接收 1 MiB。
	private static final int MAX_ASR_RESPONSE_BYTES = 1024 * 1024;

	private final OkHttpClient client = new OkHttpClient.Builder().connectTimeout(Duration.ofSeconds(10))
		.readTimeout(Duration.ofSeconds(120))
		.callTimeout(Duration.ofSeconds(120))
		.retryOnConnectionFailure(false)
		.followRedirects(false)
		.followSslRedirects(false)
		.build();

	/** {@inheritDoc} */
	@Override
	public String transcribe(AiModelEntity model, byte[] wav) {
		if (Objects.isNull(wav) || wav.length <= 44 || wav.length > 8 * 1024 * 1024) {
			throw new IllegalArgumentException("请提供不超过 8 MiB 的有效 WAV 录音");
		}
		RequestBody body = new MultipartBody.Builder().setType(MultipartBody.FORM)
			.addFormDataPart("file", "recording.wav", RequestBody.create(MediaType.get("audio/wav"), wav))
			.build();
		String result = new String(execute(model, "asr", body, MAX_ASR_RESPONSE_BYTES), StandardCharsets.UTF_8);
		JSONObject response = JSONUtil.parseObj(result);
		if (StrUtil.isBlank(response.getStr("text"))) {
			throw new IllegalStateException("DeepSeek 未返回有效识别文本");
		}
		return result;
	}

	/** {@inheritDoc} */
	@Override
	public byte[] synthesize(AiModelEntity model, AiVoiceCompletionsDTO input) {
		String text = StrUtil.trim(input.getInput());
		if (StrUtil.isBlank(text) || text.length() > 500) {
			throw new IllegalArgumentException("语音合成文本须为 1 至 500 字符");
		}
		JSONObject ext = StrUtil.isBlank(model.getExtData()) ? new JSONObject() : JSONUtil.parseObj(model.getExtData());
		String voice = StrUtil.blankToDefault(input.getVoice(), StrUtil.blankToDefault(ext.getStr("timbre"), "stella"));
		if (!StrUtil.equalsAny(voice, "stella", "tide")) {
			throw new IllegalArgumentException("DeepSeek 音色仅支持 stella、tide");
		}
		String payload = new JSONObject().set("text", text)
			.set("voice_id", voice)
			.set("format", "wav")
			.set("filter_markdown", true)
			.toString();
		byte[] audio = execute(model, "tts", RequestBody.create(MediaType.get("application/json"), payload),
				MAX_TTS_RESPONSE_BYTES);
		if (audio.length <= 44 || !"RIFF".equals(new String(audio, 0, 4, StandardCharsets.US_ASCII))
				|| !"WAVE".equals(new String(audio, 8, 4, StandardCharsets.US_ASCII))) {
			throw new IllegalStateException("DeepSeek 未返回有效 WAV 音频");
		}
		return audio;
	}

	// 限制响应读取量，包含未声明 Content-Length 的分块响应。
	private byte[] execute(AiModelEntity model, String tool, RequestBody body, int maxResponseBytes) {
		if (StrUtil.isBlank(model.getApiKey())) {
			throw new IllegalArgumentException("请配置 DeepSeek 厂商 API Key");
		}
		String base = StrUtil.blankToDefault(model.getBaseUrl(), "https://api.deepseek.com")
			.replaceAll("/+$", StrUtil.EMPTY);
		String endpoint = base + (base.endsWith("/v1") ? "/tools/" : "/v1/tools/") + tool;
		Request request = new Request.Builder().url(endpoint)
			.header("Authorization", "Bearer " + model.getApiKey())
			.post(body)
			.build();
		try (Response response = client.newCall(request).execute()) {
			if (!response.isSuccessful()) {
				throw new IllegalStateException("DeepSeek 语音请求失败（HTTP " + response.code() + "）");
			}
			if (Objects.isNull(response.body())) {
				throw new IllegalStateException("DeepSeek 语音响应为空");
			}
			if (response.body().contentLength() > maxResponseBytes) {
				throw new IllegalStateException("DeepSeek 语音响应超过大小限制");
			}
			byte[] result = response.body().byteStream().readNBytes(maxResponseBytes + 1);
			if (result.length > maxResponseBytes) {
				throw new IllegalStateException("DeepSeek 语音响应超过大小限制");
			}
			return result;
		}
		catch (IOException e) {
			throw new IllegalStateException("DeepSeek 语音请求或音频接收失败，请稍后重试", e);
		}
	}

}
