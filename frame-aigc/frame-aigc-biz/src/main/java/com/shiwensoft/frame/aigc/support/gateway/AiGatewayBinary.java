package com.shiwensoft.frame.aigc.support.gateway;

import lombok.experimental.UtilityClass;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.util.UUID;

/**
 * AI 网关紧凑二进制字段转换。
 *
 * @author frame
 * @date 2026/08/16
 */
@UtilityClass
public class AiGatewayBinary {

	public static byte[] uuid(String value) {
		UUID uuid = UUID.fromString(value);
		return ByteBuffer.allocate(16)
			.putLong(uuid.getMostSignificantBits())
			.putLong(uuid.getLeastSignificantBits())
			.array();
	}

	public static String uuid(byte[] value) {
		if (value == null || value.length != 16) {
			return null;
		}
		ByteBuffer buffer = ByteBuffer.wrap(value);
		return new UUID(buffer.getLong(), buffer.getLong()).toString();
	}

	public static byte[] ip(String value) {
		if (value == null) {
			return null;
		}
		try {
			return InetAddress.getByName(value).getAddress();
		}
		catch (UnknownHostException exception) {
			return null;
		}
	}

	public static String ip(byte[] value) {
		if (value == null) {
			return null;
		}
		try {
			return InetAddress.getByAddress(value).getHostAddress();
		}
		catch (UnknownHostException exception) {
			return null;
		}
	}

}
