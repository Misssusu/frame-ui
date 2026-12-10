package com.shiwensoft.frame.aigc.support.audio;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link VolcengineSpeechProtocol} 单元测试。
 *
 * @author frame
 * @date 2026/06/20
 */
class VolcengineSpeechProtocolTests {

	@Test
	void decodeAudioOnlyServerResponseWithSequence() {
		byte[] payload = new byte[] { 1, 2, 3, 4 };
		ByteBuffer frame = ByteBuffer.allocate(4 + 4 + 4 + payload.length).order(ByteOrder.BIG_ENDIAN);
		frame.put((byte) 0x11);
		frame.put((byte) 0xB1);
		frame.put((byte) 0x00);
		frame.put((byte) 0x00);
		frame.putInt(7);
		frame.putInt(payload.length);
		frame.put(payload);

		VolcengineSpeechProtocol.Message message = VolcengineSpeechProtocol.decode(frame.array());

		assertThat(message.type()).isEqualTo(VolcengineSpeechProtocol.MessageType.AUDIO_ONLY_SERVER);
		assertThat(message.sequence()).isEqualTo(7);
		assertThat(message.payload()).containsExactly(payload);
	}

	@Test
	void decodeTtsAudioOnlyServerResponseWithEvent() {
		String sessionId = "e99c9bfa-7ab4-4d38-a334-4562a7ad947e";
		byte[] sessionIdBytes = sessionId.getBytes();
		byte[] payload = new byte[] { 10, 20, 30, 40 };
		ByteBuffer frame = ByteBuffer.allocate(4 + 4 + 4 + sessionIdBytes.length + 4 + payload.length)
				.order(ByteOrder.BIG_ENDIAN);
		frame.put((byte) 0x11);
		frame.put((byte) 0xB4);
		frame.put((byte) 0x00);
		frame.put((byte) 0x00);
		frame.putInt(352);
		frame.putInt(sessionIdBytes.length);
		frame.put(sessionIdBytes);
		frame.putInt(payload.length);
		frame.put(payload);

		VolcengineSpeechProtocol.Message message = VolcengineSpeechProtocol.decode(frame.array());

		assertThat(message.type()).isEqualTo(VolcengineSpeechProtocol.MessageType.AUDIO_ONLY_SERVER);
		assertThat(message.event()).isEqualTo(352);
		assertThat(message.sessionId()).isEqualTo(sessionId);
		assertThat(message.payload()).containsExactly(payload);
	}

	@Test
	void decodeTtsSessionFinishedWithEvent() {
		String sessionId = "e99c9bfa-7ab4-4d38-a334-4562a7ad947e";
		byte[] sessionIdBytes = sessionId.getBytes();
		ByteBuffer frame = ByteBuffer.allocate(4 + 4 + 4 + sessionIdBytes.length).order(ByteOrder.BIG_ENDIAN);
		frame.put((byte) 0x11);
		frame.put((byte) 0x94);
		frame.put((byte) 0x00);
		frame.put((byte) 0x00);
		frame.putInt(152);
		frame.putInt(sessionIdBytes.length);
		frame.put(sessionIdBytes);

		VolcengineSpeechProtocol.Message message = VolcengineSpeechProtocol.decode(frame.array());

		assertThat(message.type()).isEqualTo(VolcengineSpeechProtocol.MessageType.FULL_SERVER_RESPONSE);
		assertThat(message.event()).isEqualTo(152);
		assertThat(message.sessionId()).isEqualTo(sessionId);
		assertThat(message.sessionFinished()).isTrue();
	}

	@Test
	void decodeLastPacketWithoutSequence() {
		byte[] payload = new byte[] { 1, 2, 3, 4 };
		ByteBuffer frame = ByteBuffer.allocate(4 + 4 + payload.length).order(ByteOrder.BIG_ENDIAN);
		frame.put((byte) 0x11);
		frame.put((byte) 0x92);
		frame.put((byte) 0x00);
		frame.put((byte) 0x00);
		frame.putInt(payload.length);
		frame.put(payload);

		VolcengineSpeechProtocol.Message message = VolcengineSpeechProtocol.decode(frame.array());

		assertThat(message.type()).isEqualTo(VolcengineSpeechProtocol.MessageType.FULL_SERVER_RESPONSE);
		assertThat(message.sequence()).isZero();
		assertThat(message.lastPacket()).isTrue();
		assertThat(message.payload()).containsExactly(payload);
	}

}
