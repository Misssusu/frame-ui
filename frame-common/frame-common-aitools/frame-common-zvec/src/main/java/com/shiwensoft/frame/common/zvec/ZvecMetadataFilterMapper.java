package com.shiwensoft.frame.common.zvec;

import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.comparison.IsEqualTo;
import dev.langchain4j.store.embedding.filter.comparison.IsIn;
import dev.langchain4j.store.embedding.filter.logical.And;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** 将现有 LangChain4j 权限过滤转换为 Zvec 检索前过滤。 */
final class ZvecMetadataFilterMapper {

	static String field(String key) {
		return "m_" + UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
	}

	String map(Filter filter, Set<String> fields) {
		if (Objects.isNull(filter)) {
			return null;
		}
		if (filter instanceof And and) {
			return "(" + map(and.left(), fields) + ") AND (" + map(and.right(), fields) + ")";
		}
		if (filter instanceof IsEqualTo eq) {
			return fields.contains(field(eq.key())) ? field(eq.key()) + " = " + literal(eq.comparisonValue())
					: "metadata IS NULL";
		}
		if (filter instanceof IsIn in) {
			if (!fields.contains(field(in.key())) || in.comparisonValues().isEmpty()) {
				return "metadata IS NULL";
			}
			return field(in.key()) + " IN ("
					+ in.comparisonValues()
						.stream()
						.map(ZvecMetadataFilterMapper::literal)
						.collect(Collectors.joining(", "))
					+ ")";
		}
		throw new IllegalArgumentException("Zvec 仅支持 IsEqualTo、IsIn 和 And: " + filter.getClass().getSimpleName());
	}

	static String value(Object value) {
		if (value instanceof Number number) {
			if (!Double.isFinite(number.doubleValue())) {
				throw new IllegalArgumentException("过滤值必须是有限数值");
			}
			return "n:" + new java.math.BigDecimal(number.toString()).stripTrailingZeros().toPlainString();
		}
		if (value instanceof UUID uuid) {
			return "u:" + uuid;
		}
		if (value instanceof String text) {
			return "s:" + text;
		}
		throw new IllegalArgumentException("不支持的过滤值类型: " + value);
	}

	private static String literal(Object input) {
		// 十六进制编码确保字符串值不包含 SQL 引号、转义或操作符。
		return "'" + java.util.HexFormat.of().formatHex(value(input).getBytes(StandardCharsets.UTF_8)) + "'";
	}

}
