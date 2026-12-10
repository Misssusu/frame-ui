package com.shiwensoft.frame.aigc.support.gateway.masking;

import cn.hutool.core.util.StrUtil;
import cn.hutool.core.map.MapUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;

import static com.shiwensoft.frame.aigc.support.gateway.masking.GatewayMaskingSession.*;

/** 有界 JSON/SSE 解码；工具参数完整验证后一次交付，普通正文只缓冲占位符尾部。 */
public final class GatewayMaskingResponse {

	private static final List<String> TEXT_FIELDS = List.of("content", "refusal", "reasoning_content");
	private final GatewayMaskingSession session;
	private final boolean streaming;
	private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
	private final StringBuilder data = new StringBuilder();
	private final Map<Integer, Choice> choices = new LinkedHashMap<>();
	private boolean done;

	private int bufferedCharacters;

	/**
	 * 为单个上游响应创建还原器，复用当前请求的映射与响应格式。
	 * @param session 非 null 的请求脱敏会话，调用方负责最终关闭
	 * @param streaming 是否按 SSE 事件解析；false 时在完整 JSON 验证后输出
	 */
	public GatewayMaskingResponse(GatewayMaskingSession session, boolean streaming) {
		this.session = session;
		this.streaming = streaming;
	}

	/**
	 * 按顺序还原上游字节流；结构化正文和工具参数完整验证后输出。
	 * 返回流仅允许订阅一次，完成、异常及取消均清理本还原器的缓冲。
	 * @param source 非 null 的上游字节流
	 * @return 还原后的字节流；失败以固定 MaskingException 终止，SSE 先发固定错误事件
	 */
	public Flux<byte[]> apply(Flux<byte[]> source) {
		return source.concatMap(chunk -> Flux.fromIterable(accept(chunk)))
				.concatWith(Flux.defer(() -> Flux.fromIterable(finish())))
				.onErrorResume(error -> {
					// 固定错误码不含原文，透传给审计与客户端便于定位；其他异常统一为 masking_response_failed。
					String code = error instanceof MaskingException ? error.getMessage() : "masking_response_failed";
					session.outcome(code);
					// 仅 SSE 能在已提交的响应头之后发送协议错误，不发送 [DONE] 或成功 finish_reason。
					Flux<byte[]> notice = streaming ? Flux.just(encode("data: {\"error\":{\"type\":\"api_error\","
							+ "\"code\":\"" + code + "\",\"message\":\"脱敏响应处理失败\"}}\n\n")) : Flux.empty();
					return notice.concatWith(Mono.error(failure(code)));
				})
				.doFinally(signal -> {
					bytes.reset();
					data.setLength(0);
					choices.clear();
					bufferedCharacters = 0;
				});
	}

	private List<byte[]> accept(byte[] chunk) {
		List<byte[]> result = new ArrayList<>();
		if (!streaming) {
			checkSize(bytes.size() + chunk.length);
			bytes.writeBytes(chunk);
			return result;
		}
		for (byte value : chunk) {
			if (value != StrUtil.C_LF) {
				checkSize(bytes.size() + data.length() + 1);
				bytes.write(value);
				continue;
			}
			String line = decode(bytes.toByteArray());
			bytes.reset();
			if (line.endsWith(StrUtil.CR)) line = line.substring(0, line.length() - 1);
			if (StrUtil.isEmpty(line)) {
				if (StrUtil.isNotEmpty(data)) {
					result.add(event(data.toString()));
					data.setLength(0);
				}
			}
			else if (line.startsWith("data:")) {
				if (StrUtil.isNotEmpty(data)) data.append(StrUtil.C_LF);
				String part = line.substring(5);
				data.append(part.startsWith(StrUtil.SPACE) ? part.substring(1) : part);
			}
			else if (line.startsWith(StrUtil.COLON)) result.add(encode(": keepalive\n\n"));
			else if (line.startsWith("event:") && !line.substring(6).trim().equals("message"))
				throw failure("masking_unsupported_response");
		}
		return result;
	}

	private byte[] event(String value) {
		if (done) throw failure("masking_invalid_stream");
		if ("[DONE]".equals(value)) {
			if (MapUtil.isEmpty(choices) || choices.values().stream().anyMatch(choice -> !choice.finished))
				throw failure("masking_incomplete_stream");
			done = true;
			return encode("data: [DONE]\n\n");
		}
		JsonNode root = session.parse(value);
		if (!root.isObject() || root.has("error") || !root.path("choices").isArray())
			throw failure("masking_unsupported_response");
		for (JsonNode node : root.get("choices")) {
			if (!node.path("index").isInt() || !node.path("delta").isObject())
				throw failure("masking_unsupported_response");
			int index = node.get("index").intValue();
			if (index < 0 || index > 127 || choices.size() >= 128 && !choices.containsKey(index))
				throw failure("masking_limit_exceeded");
			Choice choice = choices.computeIfAbsent(index, ignored -> new Choice());
			if (choice.finished) throw failure("masking_invalid_stream");
			ObjectNode delta = (ObjectNode) node.get("delta");
			checkFields(delta, Set.of("role", "content", "refusal", "reasoning_content", "tool_calls"));
			for (String field : TEXT_FIELDS) {
				if ("content".equals(field) && session.structuredContent()) {
					JsonNode content = delta.remove(field);
					if (Objects.nonNull(content) && !content.isNull()) {
						if (!content.isTextual()) throw failure("masking_unsupported_response");
						reserve(choice, content.asText().length());
						choice.structuredContent.append(content.asText());
					}
				}
				else restoreDelta(delta, choice, field);
			}
			bufferTools(delta, choice);
			if (!node.path("finish_reason").isNull() && node.has("finish_reason")) {
				for (var tail : choice.tails.entrySet()) {
					if (StrUtil.isNotEmpty(tail.getValue()))
						delta.put(tail.getKey(), delta.path(tail.getKey()).asText(StrUtil.EMPTY) + tail.getValue());
				}
				choice.tails.clear();
				if (StrUtil.isNotEmpty(choice.structuredContent)) {
					delta.put("content", restoreStructuredContent(choice.structuredContent.toString()));
					choice.structuredContent.setLength(0);
					choice.structuredContent.trimToSize();
				}
				if (MapUtil.isNotEmpty(choice.tools)) {
					if (!"tool_calls".equals(node.path("finish_reason").asText()))
						throw failure("masking_incomplete_tool");
					ArrayNode tools = delta.putArray("tool_calls");
					for (var entry : choice.tools.entrySet()) {
						ObjectNode tool = entry.getValue();
						((ObjectNode) tool.get("function")).put("arguments", choice.arguments.get(entry.getKey()).toString());
						restoreTool(tool);
						tools.add(tool);
					}
					choice.tools.clear();
					choice.arguments.clear();
				}
				bufferedCharacters -= choice.bufferedCharacters;
				choice.bufferedCharacters = 0;
				choice.finished = true;
			}
		}
		return encode("data: " + root + "\n\n");
	}

	private void restoreDelta(ObjectNode delta, Choice choice, String field) {
		JsonNode node = delta.get(field);
		if (Objects.isNull(node) || node.isNull()) return;
		if (!node.isTextual()) throw failure("masking_unsupported_response");
		String text = choice.tails.getOrDefault(field, StrUtil.EMPTY) + node.asText();
		int hold = pendingTokenStart(text);
		choice.tails.put(field, text.substring(hold));
		delta.put(field, session.restore(text.substring(0, hold)));
	}

	private void bufferTools(ObjectNode delta, Choice choice) {
		JsonNode fragments = delta.remove("tool_calls");
		if (Objects.isNull(fragments) || fragments.isNull()) return;
		if (!fragments.isArray()) throw failure("masking_unsupported_response");
		for (JsonNode fragment : fragments) {
			checkFields(fragment, Set.of("index", "id", "type", "function"));
			if (!fragment.path("index").isInt()) throw failure("masking_unsupported_response");
			int index = fragment.get("index").intValue();
			if (index < 0 || index > 127) throw failure("masking_limit_exceeded");
			ObjectNode tool = choice.tools.computeIfAbsent(index, ignored -> {
				ObjectNode result = ((ObjectNode) fragment).objectNode();
				result.put("index", index);
				result.putObject("function");
				choice.arguments.put(index, new StringBuilder());
				return result;
			});
			for (String key : List.of("id", "type")) reserve(choice, mergeIdentifier(tool, fragment, key));
			JsonNode function = fragment.get("function");
			if (Objects.nonNull(function)) {
				checkFields(function, Set.of("name", "arguments"));
				ObjectNode target = (ObjectNode) tool.get("function");
				reserve(choice, mergeIdentifier(target, function, "name"));
				if (function.has("arguments")) {
					if (!function.get("arguments").isTextual()) throw failure("masking_invalid_tool");
					String part = function.get("arguments").asText();
					reserve(choice, part.length());
					choice.arguments.get(index).append(part);
				}
			}
		}
	}

	private int mergeIdentifier(ObjectNode target, JsonNode source, String key) {
		if (!source.has(key)) return 0;
		if (!source.get(key).isTextual() || target.has(key) && !target.get(key).equals(source.get(key)))
			throw failure("masking_invalid_tool");
		int added = target.has(key) ? 0 : source.get(key).asText().length();
		target.set(key, source.get(key));
		return added;
	}

	private void restoreTool(ObjectNode tool) {
		checkFields(tool, Set.of("index", "id", "type", "function"));
		checkFields(tool.path("function"), Set.of("name", "arguments"));
		if (!tool.path("id").isTextual() || !"function".equals(tool.path("type").asText())
				|| !tool.path("function").path("name").isTextual()
				|| !tool.path("function").path("arguments").isTextual()) throw failure("masking_invalid_tool");
		ObjectNode function = (ObjectNode) tool.get("function");
		if (StrUtil.isBlank(tool.get("id").asText()) || StrUtil.isBlank(function.get("name").asText())
				|| containsToken(tool.get("id").asText()) || containsToken(function.get("name").asText()))
			throw failure("masking_invalid_tool");
		JsonNode arguments = session.parse(function.get("arguments").asText());
		if (!arguments.isObject()) throw failure("masking_invalid_tool");
		function.put("arguments", session.restoreBusiness(arguments).toString());
	}

	private List<byte[]> finish() {
		if (streaming) {
			if (!done || bytes.size() > 0 || StrUtil.isNotEmpty(data)) throw failure("masking_incomplete_stream");
			return List.of();
		}
		JsonNode root = session.parse(decode(bytes.toByteArray()));
		if (!root.isObject() || root.has("error") || !root.path("choices").isArray() || root.path("choices").isEmpty())
			throw failure("masking_unsupported_response");
		for (JsonNode choice : root.get("choices")) {
			JsonNode message = choice.path("message");
			checkFields(message, Set.of("role", "content", "refusal", "reasoning_content", "tool_calls"));
			for (String field : TEXT_FIELDS) {
				if (message.hasNonNull(field)) {
					if (!message.get(field).isTextual()) throw failure("masking_unsupported_response");
					String text = message.get(field).asText();
					((ObjectNode) message).put(field, "content".equals(field) && session.structuredContent() && StrUtil.isNotEmpty(text)
							? restoreStructuredContent(text) : session.restore(text));
				}
			}
			if (message.has("tool_calls")) {
				if (!message.get("tool_calls").isArray()
						|| !"tool_calls".equals(choice.path("finish_reason").asText()))
					throw failure("masking_invalid_tool");
				for (JsonNode tool : message.get("tool_calls")) {
					if (!tool.isObject()) throw failure("masking_invalid_tool");
					restoreTool((ObjectNode) tool);
				}
			}
		}
		return List.of(encode(root.toString()));
	}

	/** 按结构还原字符串值，重新序列化时保留引号、反斜杠等 JSON 转义。 */
	private String restoreStructuredContent(String content) {
		return session.restoreBusiness(session.parse(content)).toString();
	}

	/** 所有 choice 的工具参数与结构化正文共享总预算，追加前检查。 */
	private void reserve(Choice choice, int length) {
		checkSize(bufferedCharacters + length);
		bufferedCharacters += length;
		choice.bufferedCharacters += length;
	}

	private String decode(byte[] value) {
		try {
			return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
					.decode(ByteBuffer.wrap(value)).toString();
		}
		catch (Exception exception) { throw failure("masking_invalid_encoding"); }
	}

	private static byte[] encode(String value) { return value.getBytes(StandardCharsets.UTF_8); }

	private static final class Choice {
		private final Map<String, String> tails = new LinkedHashMap<>();
		private final Map<Integer, ObjectNode> tools = new LinkedHashMap<>();
		private final Map<Integer, StringBuilder> arguments = new LinkedHashMap<>();
		private final StringBuilder structuredContent = new StringBuilder();
		private int bufferedCharacters;
		private boolean finished;
	}
}
