package com.shiwensoft.frame.aigc.support.gateway;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * AI 网关 IP 白名单规则规范化与匹配器。
 *
 * @author frame
 * @date 2026/08/18
 */
public final class AiGatewayIpRules {

	/**
	 * 单个租户最多允许的 IP 规则数。
	 */
	public static final int MAX_RULES = 100;

	/**
	 * IP 规则原始文本最大长度。
	 */
	public static final int MAX_INPUT_LENGTH = 16 * 1024;

	private static final Pattern IPV6_TEXT = Pattern.compile("[0-9a-fA-F:.]+");

	private static final int MAX_PORT = 65535;

	private AiGatewayIpRules() {
	}

	/**
	 * 规范化逗号或换行分隔的 IP 规则。
	 * @param input 原始规则，blank 表示不限制来源
	 * @return 每行一条的规范化规则，blank 输入返回空串
	 */
	public static String normalize(String input) {
		if (StrUtil.isBlank(input)) {
			return StrUtil.EMPTY;
		}
		if (input.length() > MAX_INPUT_LENGTH) {
			throw new IllegalArgumentException("IP 规则不能超过 " + MAX_INPUT_LENGTH + " 个字符");
		}
		List<String> values = Arrays.stream(input.split("[,\\r\\n]+"))
			.map(StrUtil::trim)
			.filter(StrUtil::isNotEmpty)
			.toList();
		if (values.size() > MAX_RULES) {
			throw new IllegalArgumentException("IP 规则不能超过 " + MAX_RULES + " 条");
		}
		List<String> invalid = new ArrayList<>();
		Set<String> normalized = new LinkedHashSet<>();
		for (String value : values) {
			try {
				normalized.add(parseRule(value, true).normalized());
			}
			catch (IllegalArgumentException exception) {
				invalid.add(display(value));
			}
		}
		if (CollUtil.isNotEmpty(invalid)) {
			throw new IllegalArgumentException(
					"IP 规则格式不合法: " + StrUtil.join(StrUtil.COMMA + StrUtil.SPACE, invalid));
		}
		return StrUtil.join(StrUtil.LF, normalized);
	}

	/**
	 * 判断客户端 IP 是否命中任一规则。空规则不命中。
	 * @param normalizedRules 已规范化规则
	 * @param clientIp 客户端数字 IP
	 * @return 是否命中
	 */
	public static boolean matchesAny(String normalizedRules, String clientIp) {
		if (StrUtil.isBlank(normalizedRules)) {
			return false;
		}
		byte[] address = parseAddress(clientIp);
		boolean matched = false;
		for (String value : normalizedRules.split("[\\r\\n]+")) {
			if (parseRule(value, false).matches(address)) {
				matched = true;
			}
		}
		return matched;
	}

	/**
	 * 判断允许规则。空规则允许全部来源。
	 * @param normalizedRules 已规范化规则
	 * @param clientIp 客户端数字 IP
	 * @return 是否允许
	 */
	public static boolean allows(String normalizedRules, String clientIp) {
		return StrUtil.isBlank(normalizedRules) || matchesAny(normalizedRules, clientIp);
	}

	/**
	 * 将数字 IP 规范化，拒绝域名、zone id 与非标准 IPv4。
	 * @param value 原始 IP，允许带方括号或端口的转发 hop
	 * @return 规范化 IP
	 */
	public static String normalizeAddress(String value) {
		return canonical(parseAddress(value));
	}

	private static Rule parseRule(String value, boolean wildcardAllowed) {
		String trimmed = StrUtil.trimToEmpty(value);
		if (StrUtil.isEmpty(trimmed)) {
			throw new IllegalArgumentException("IP 规则不能为空");
		}
		if (trimmed.indexOf('*') >= 0) {
			if (!wildcardAllowed) {
				throw new IllegalArgumentException("规范化规则不能包含通配符");
			}
			return parseWildcard(trimmed);
		}
		int separator = trimmed.indexOf(StrUtil.C_SLASH);
		if (separator < 0) {
			byte[] address = parseAddress(trimmed);
			return new Rule(address, address.length * Byte.SIZE, canonical(address));
		}
		if (separator == 0 || separator != trimmed.lastIndexOf(StrUtil.C_SLASH)
				|| separator == trimmed.length() - 1) {
			throw new IllegalArgumentException("CIDR 格式不合法");
		}
		String addressText = trimmed.substring(0, separator);
		byte[] address = parseAddress(addressText);
		String prefixText = trimmed.substring(separator + 1);
		if (!prefixText.chars().allMatch(Character::isDigit)) {
			throw new IllegalArgumentException("CIDR 前缀不合法");
		}
		int prefix;
		try {
			prefix = Integer.parseInt(prefixText);
		}
		catch (NumberFormatException exception) {
			throw new IllegalArgumentException("CIDR 前缀不合法", exception);
		}
		if (address.length == 4 && addressText.indexOf(StrUtil.C_COLON) >= 0 && prefix >= 96) {
			prefix -= 96;
		}
		if (prefix < 0 || prefix > address.length * Byte.SIZE) {
			throw new IllegalArgumentException("CIDR 前缀超出地址范围");
		}
		byte[] network = network(address, prefix);
		if (prefix == network.length * Byte.SIZE) {
			return new Rule(network, prefix, canonical(network));
		}
		return new Rule(network, prefix, canonical(network) + StrUtil.SLASH + prefix);
	}

	private static Rule parseWildcard(String value) {
		String[] segments = value.split("\\.", -1);
		if (segments.length != 4) {
			throw new IllegalArgumentException("IPv4 通配符必须包含四段");
		}
		byte[] address = new byte[4];
		int fixed = 0;
		boolean wildcardStarted = false;
		for (int index = 0; index < segments.length; index++) {
			String segment = segments[index];
			if ("*".equals(segment)) {
				wildcardStarted = true;
				continue;
			}
			if (wildcardStarted) {
				throw new IllegalArgumentException("IPv4 通配符只能连续出现在尾部");
			}
			address[index] = parseIpv4Segment(segment);
			fixed++;
		}
		if (fixed == 0 || fixed == 4) {
			throw new IllegalArgumentException("IPv4 通配符至少保留一段并省略一段");
		}
		int prefix = fixed * Byte.SIZE;
		return new Rule(address, prefix, canonical(address) + StrUtil.SLASH + prefix);
	}

	private static byte[] parseAddress(String value) {
		String trimmed = unwrapForwardedHop(StrUtil.trimToEmpty(value));
		if (StrUtil.isEmpty(trimmed)) {
			throw new IllegalArgumentException("IP 地址不能为空");
		}
		if (trimmed.indexOf(StrUtil.C_COLON) < 0) {
			return parseIpv4(trimmed);
		}
		if (trimmed.indexOf('%') >= 0 || !IPV6_TEXT.matcher(trimmed).matches()) {
			throw new IllegalArgumentException("IPv6 地址格式不合法");
		}
		try {
			return normalizeMappedIpv4(InetAddress.getByName(trimmed).getAddress());
		}
		catch (UnknownHostException exception) {
			throw new IllegalArgumentException("IPv6 地址格式不合法", exception);
		}
	}

	/**
	 * 去掉转发 hop 上的方括号与端口，例如 {@code [2001:db8::1]:443}、{@code 203.0.113.9:8080}。
	 */
	private static String unwrapForwardedHop(String value) {
		if (StrUtil.isEmpty(value)) {
			return value;
		}
		if (value.charAt(0) == StrUtil.C_BRACKET_START) {
			int end = value.indexOf(StrUtil.C_BRACKET_END);
			if (end <= 1) {
				throw new IllegalArgumentException("IPv6 地址格式不合法");
			}
			String remainder = value.substring(end + 1);
			if (StrUtil.isNotEmpty(remainder) && !isDecimalPort(remainder)) {
				throw new IllegalArgumentException("IPv6 地址格式不合法");
			}
			return value.substring(1, end);
		}
		int colon = value.indexOf(StrUtil.C_COLON);
		if (colon > 0 && colon == value.lastIndexOf(StrUtil.C_COLON)
				&& value.indexOf(StrUtil.C_DOT) >= 0 && isDecimalPort(value.substring(colon))) {
			return value.substring(0, colon);
		}
		return value;
	}

	private static boolean isDecimalPort(String value) {
		if (value.length() < 2 || value.charAt(0) != StrUtil.C_COLON) {
			return false;
		}
		String port = value.substring(1);
		if (StrUtil.isEmpty(port) || !port.chars().allMatch(Character::isDigit)) {
			return false;
		}
		try {
			int number = Integer.parseInt(port);
			return number >= 0 && number <= MAX_PORT;
		}
		catch (NumberFormatException exception) {
			return false;
		}
	}

	private static byte[] parseIpv4(String value) {
		String[] segments = value.split("\\.", -1);
		if (segments.length != 4) {
			throw new IllegalArgumentException("IPv4 地址必须包含四段");
		}
		byte[] address = new byte[4];
		for (int index = 0; index < segments.length; index++) {
			address[index] = parseIpv4Segment(segments[index]);
		}
		return address;
	}

	private static byte parseIpv4Segment(String value) {
		if (StrUtil.isEmpty(value) || value.length() > 3 || (value.length() > 1 && value.charAt(0) == '0')
				|| !value.chars().allMatch(Character::isDigit)) {
			throw new IllegalArgumentException("IPv4 地址段格式不合法");
		}
		int number = Integer.parseInt(value);
		if (number > 255) {
			throw new IllegalArgumentException("IPv4 地址段超出范围");
		}
		return (byte) number;
	}

	private static byte[] normalizeMappedIpv4(byte[] address) {
		if (address.length != 16) {
			return address;
		}
		for (int index = 0; index < 10; index++) {
			if (address[index] != 0) {
				return address;
			}
		}
		if (address[10] != (byte) 0xff || address[11] != (byte) 0xff) {
			return address;
		}
		return Arrays.copyOfRange(address, 12, 16);
	}

	private static byte[] network(byte[] address, int prefix) {
		byte[] result = Arrays.copyOf(address, address.length);
		int fullBytes = prefix / Byte.SIZE;
		int remainingBits = prefix % Byte.SIZE;
		if (remainingBits > 0) {
			result[fullBytes] &= (byte) (0xff << (Byte.SIZE - remainingBits));
			fullBytes++;
		}
		Arrays.fill(result, fullBytes, result.length, (byte) 0);
		return result;
	}

	private static String canonical(byte[] address) {
		if (address.length == 4) {
			return Byte.toUnsignedInt(address[0]) + StrUtil.DOT + Byte.toUnsignedInt(address[1]) + StrUtil.DOT
					+ Byte.toUnsignedInt(address[2]) + StrUtil.DOT + Byte.toUnsignedInt(address[3]);
		}
		int[] groups = new int[8];
		for (int index = 0; index < groups.length; index++) {
			groups[index] = Byte.toUnsignedInt(address[index * 2]) << Byte.SIZE
					| Byte.toUnsignedInt(address[index * 2 + 1]);
		}
		int bestStart = -1;
		int bestLength = 0;
		for (int index = 0; index < groups.length;) {
			if (groups[index] != 0) {
				index++;
				continue;
			}
			int start = index;
			while (index < groups.length && groups[index] == 0) {
				index++;
			}
			if (index - start > bestLength) {
				bestStart = start;
				bestLength = index - start;
			}
		}
		if (bestLength < 2) {
			bestStart = -1;
		}
		StringBuilder result = new StringBuilder();
		for (int index = 0; index < groups.length;) {
			if (index == bestStart) {
				result.append(StrUtil.COLON).append(StrUtil.COLON);
				index += bestLength;
				continue;
			}
			if (!result.isEmpty() && result.charAt(result.length() - 1) != StrUtil.C_COLON) {
				result.append(StrUtil.COLON);
			}
			result.append(Integer.toHexString(groups[index++]));
		}
		return result.toString();
	}

	private static String display(String value) {
		return value.length() <= 128 ? value : value.substring(0, 128) + "...";
	}

	private record Rule(byte[] network, int prefix, String normalized) {

		private boolean matches(byte[] address) {
			if (network.length != address.length) {
				return false;
			}
			int fullBytes = prefix / Byte.SIZE;
			for (int index = 0; index < fullBytes; index++) {
				if (network[index] != address[index]) {
					return false;
				}
			}
			int remainingBits = prefix % Byte.SIZE;
			if (remainingBits == 0) {
				return true;
			}
			int mask = 0xff << (Byte.SIZE - remainingBits);
			return (Byte.toUnsignedInt(network[fullBytes]) & mask) == (Byte.toUnsignedInt(address[fullBytes]) & mask);
		}

	}

}
