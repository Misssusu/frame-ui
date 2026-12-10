package com.shiwensoft.frame.aigc.support.audio;

import cn.hutool.core.util.StrUtil;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * 火山引擎语音 WebSocket 二进制协议编解码。
 *
 * @author frame
 * @date 2026/6/20
 */
public final class VolcengineSpeechProtocol {

	private static final int VERSION = 0x1;

	private static final int HEADER_SIZE = 0x1;

	private static final int MESSAGE_TYPE_FULL_CLIENT_REQUEST = 0x1;

	private static final int MESSAGE_TYPE_AUDIO_ONLY_CLIENT_REQUEST = 0x2;

	private static final int MESSAGE_TYPE_FULL_SERVER_RESPONSE = 0x9;

	private static final int MESSAGE_TYPE_AUDIO_ONLY_SERVER_RESPONSE = 0xB;

	private static final int MESSAGE_TYPE_ERROR = 0xF;

	private static final int FLAG_NO_SEQUENCE = 0x0;

	private static final int FLAG_POS_SEQUENCE = 0x1;

	private static final int FLAG_LAST_PACKET = 0x2;

	private static final int FLAG_NEG_SEQUENCE = 0x3;

	private static final int FLAG_WITH_EVENT = 0x4;

	private static final int EVENT_CONNECTION_STARTED = 50;

	private static final int EVENT_CONNECTION_FAILED = 51;

	private static final int EVENT_CONNECTION_FINISHED = 52;

	private static final int EVENT_SESSION_FINISHED = 152;

	private static final int SERIALIZATION_NONE = 0x0;

	private static final int SERIALIZATION_JSON = 0x1;

	private static final int COMPRESSION_NONE = 0x0;

	private static final int COMPRESSION_GZIP = 0x1;

	private VolcengineSpeechProtocol() {
	}

	public static byte[] encodeFullClientRequest(String requestJson) {
		byte[] payload = gzip(requestJson.getBytes(StandardCharsets.UTF_8));
		return encode(MESSAGE_TYPE_FULL_CLIENT_REQUEST, FLAG_NO_SEQUENCE, SERIALIZATION_JSON, COMPRESSION_GZIP,
				payload);
	}

	public static byte[] encodeAudioOnlyRequest(byte[] audio, boolean last) {
		byte[] payload = gzip(audio == null ? new byte[0] : audio);
		return encode(MESSAGE_TYPE_AUDIO_ONLY_CLIENT_REQUEST, last ? FLAG_LAST_PACKET : FLAG_NO_SEQUENCE,
				SERIALIZATION_NONE, COMPRESSION_GZIP, payload);
	}

	/**
	 * 解析火山引擎二进制响应帧。基础帧结构：4 字节头（byte0 高 4 位版本/低 4 位 header_size；
	 * byte1 高 4 位 message_type/低 4 位 flags；byte2 高 4 位 serialization/低 4 位 compression；
	 * byte3 保留）+ 可选 4 字节序号 + 可选 4 字节 event + 可选 sessionId + 可选错误码
	 * + 4 字节 payload 长度 + payload。TTS WebSocket V3 的 WITH_EVENT 响应使用 event/sessionId
	 * 包裹真实音频 payload，不能把 sessionId 前缀当作音频数据。
	 * @param frame 完整二进制帧
	 * @return 解析后的消息
	 */
	public static Message decode(byte[] frame) {
		if (frame == null || frame.length < 8) {
			throw new IllegalArgumentException("火山语音响应帧长度非法");
		}

		int headerSize = frame[0] & 0x0F;
		int offset = headerSize * 4;
		if (frame.length < offset + 4) {
			throw new IllegalArgumentException("火山语音响应帧头非法");
		}

		int messageType = (frame[1] >> 4) & 0x0F;
		int flags = frame[1] & 0x0F;
		int compression = frame[2] & 0x0F;
		int sequence = 0;
		int errorCode = 0;
		int event = 0;
		String sessionId = null;

		if ((messageType == MESSAGE_TYPE_FULL_SERVER_RESPONSE || messageType == MESSAGE_TYPE_AUDIO_ONLY_SERVER_RESPONSE)
				&& hasSequence(flags)) {
			sequence = readInt(frame, offset);
			offset += 4;
		}

		if (flags == FLAG_WITH_EVENT) {
			event = readInt(frame, offset);
			offset += 4;
			if (messageType != MESSAGE_TYPE_ERROR && !isConnectionEvent(event)) {
				ReadStringResult result = readLengthPrefixedString(frame, offset);
				sessionId = result.value();
				offset = result.offset();
			}
			else if (isConnectionEvent(event)) {
				offset = skipLengthPrefixedBytes(frame, offset);
			}
		}

		if (messageType == MESSAGE_TYPE_ERROR) {
			errorCode = readInt(frame, offset);
			offset += 4;
		}

		byte[] payload = readPayload(frame, offset);
		if (compression == COMPRESSION_GZIP && payload.length > 0) {
			payload = gunzip(payload);
		}

		return new Message(resolveType(messageType), flags, sequence, errorCode, event, sessionId, payload);
	}

	/**
	 * 编码火山引擎二进制请求帧。帧结构：4 字节头（版本+header_size、message_type+flags、
	 * serialization+compression、保留位）+ 4 字节 payload 长度（大端）+ payload。
	 */
	private static byte[] encode(int messageType, int flags, int serialization, int compression, byte[] payload) {
		ByteBuffer buffer = ByteBuffer.allocate(8 + payload.length).order(ByteOrder.BIG_ENDIAN);
		buffer.put((byte) ((VERSION << 4) | HEADER_SIZE));
		buffer.put((byte) ((messageType << 4) | flags));
		buffer.put((byte) ((serialization << 4) | compression));
		buffer.put((byte) 0);
		buffer.putInt(payload.length);
		buffer.put(payload);
		return buffer.array();
	}

	private static int readInt(byte[] data, int offset) {
		return ByteBuffer.wrap(data, offset, 4).order(ByteOrder.BIG_ENDIAN).getInt();
	}

	private static byte[] readPayload(byte[] frame, int offset) {
		if (frame.length == offset) {
			return new byte[0];
		}
		if (frame.length < offset + 4) {
			throw new IllegalArgumentException("火山语音响应 payload 长度缺失");
		}

		int payloadSize = readInt(frame, offset);
		offset += 4;
		if (payloadSize < 0 || frame.length < offset + payloadSize) {
			throw new IllegalArgumentException("火山语音响应 payload 长度非法");
		}

		byte[] payload = new byte[payloadSize];
		System.arraycopy(frame, offset, payload, 0, payloadSize);
		return payload;
	}

	private static ReadStringResult readLengthPrefixedString(byte[] frame, int offset) {
		if (frame.length < offset + 4) {
			throw new IllegalArgumentException("火山语音响应 sessionId 长度缺失");
		}
		int length = readInt(frame, offset);
		offset += 4;
		if (length < 0 || frame.length < offset + length) {
			throw new IllegalArgumentException("火山语音响应 sessionId 长度非法");
		}
		if (length == 0) {
			return new ReadStringResult(StrUtil.EMPTY, offset);
		}
		String value = new String(frame, offset, length, StandardCharsets.UTF_8);
		return new ReadStringResult(value, offset + length);
	}

	private static int skipLengthPrefixedBytes(byte[] frame, int offset) {
		if (frame.length < offset + 4) {
			throw new IllegalArgumentException("火山语音响应连接 ID 长度缺失");
		}
		int length = readInt(frame, offset);
		offset += 4;
		if (length < 0 || frame.length < offset + length) {
			throw new IllegalArgumentException("火山语音响应连接 ID 长度非法");
		}
		return offset + length;
	}

	private static boolean hasSequence(int flags) {
		return flags == FLAG_POS_SEQUENCE || flags == FLAG_NEG_SEQUENCE;
	}

	private static boolean isConnectionEvent(int event) {
		return event == EVENT_CONNECTION_STARTED || event == EVENT_CONNECTION_FAILED || event == EVENT_CONNECTION_FINISHED;
	}

	private static MessageType resolveType(int messageType) {
		return switch (messageType) {
			case MESSAGE_TYPE_FULL_SERVER_RESPONSE -> MessageType.FULL_SERVER_RESPONSE;
			case MESSAGE_TYPE_AUDIO_ONLY_SERVER_RESPONSE -> MessageType.AUDIO_ONLY_SERVER;
			case MESSAGE_TYPE_ERROR -> MessageType.ERROR;
			default -> MessageType.UNKNOWN;
		};
	}

	private static byte[] gzip(byte[] data) {
		try (ByteArrayOutputStream output = new ByteArrayOutputStream();
				GZIPOutputStream gzip = new GZIPOutputStream(output)) {
			gzip.write(data);
			gzip.finish();
			return output.toByteArray();
		}
		catch (IOException e) {
			throw new IllegalStateException("压缩火山语音请求失败", e);
		}
	}

	private static byte[] gunzip(byte[] data) {
		try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(data));
				ByteArrayOutputStream output = new ByteArrayOutputStream()) {
			gzip.transferTo(output);
			return output.toByteArray();
		}
		catch (IOException e) {
			throw new IllegalStateException("解压火山语音响应失败", e);
		}
	}

	public enum MessageType {

		FULL_SERVER_RESPONSE,

		AUDIO_ONLY_SERVER,

		ERROR,

		UNKNOWN

	}

	private record ReadStringResult(String value, int offset) {

	}

	public record Message(MessageType type, int flags, int sequence, int errorCode, int event, String sessionId,
			byte[] payload) {

		public boolean lastPacket() {
			return flags == FLAG_LAST_PACKET || flags == FLAG_NEG_SEQUENCE;
		}

		public boolean sessionFinished() {
			return event == EVENT_SESSION_FINISHED;
		}

		public String payloadText() {
			return payload == null || payload.length == 0 ? StrUtil.EMPTY : new String(payload, StandardCharsets.UTF_8);
		}

	}

}
