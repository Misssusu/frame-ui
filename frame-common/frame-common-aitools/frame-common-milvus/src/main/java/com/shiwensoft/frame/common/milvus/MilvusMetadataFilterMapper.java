/*
 * Copyright (c) 2020 pig4cloud Authors. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.shiwensoft.frame.common.milvus;

import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.comparison.*;
import dev.langchain4j.store.embedding.filter.logical.And;
import dev.langchain4j.store.embedding.filter.logical.Not;
import dev.langchain4j.store.embedding.filter.logical.Or;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static java.lang.String.format;
import static java.util.stream.Collectors.toList;

/**
 * Milvus 元数据过滤器映射器
 * <p>
 * 将 LangChain4j 的 {@link Filter} 对象转换为 Milvus 支持的过滤表达式字符串。
 * 支持以下过滤操作：
 * <ul>
 *     <li>比较操作：等于、不等于、大于、大于等于、小于、小于等于、包含</li>
 *     <li>集合操作：in、not in</li>
 *     <li>逻辑操作：and、or、not</li>
 * </ul>
 * </p>
 *
 * @author frame
 * @since 2024/12/01
 */
class MilvusMetadataFilterMapper {

	/**
	 * 将 LangChain4j Filter 转换为 Milvus 过滤表达式
	 *
	 * @param filter            过滤条件
	 * @param metadataFieldName 元数据字段名称
	 * @return Milvus 过滤表达式字符串
	 * @throws UnsupportedOperationException 当遇到不支持的过滤器类型时抛出
	 */
	static String map(Filter filter, String metadataFieldName) {
		if (filter instanceof ContainsString containsString) {
			return mapContains(containsString, metadataFieldName);
		}
		else if (filter instanceof IsEqualTo isEqualTo) {
			return mapEqual(isEqualTo, metadataFieldName);
		}
		else if (filter instanceof IsNotEqualTo isNotEqualTo) {
			return mapNotEqual(isNotEqualTo, metadataFieldName);
		}
		else if (filter instanceof IsGreaterThan isGreaterThan) {
			return mapGreaterThan(isGreaterThan, metadataFieldName);
		}
		else if (filter instanceof IsGreaterThanOrEqualTo isGreaterThanOrEqualTo) {
			return mapGreaterThanOrEqual(isGreaterThanOrEqualTo, metadataFieldName);
		}
		else if (filter instanceof IsLessThan isLessThan) {
			return mapLessThan(isLessThan, metadataFieldName);
		}
		else if (filter instanceof IsLessThanOrEqualTo isLessThanOrEqualTo) {
			return mapLessThanOrEqual(isLessThanOrEqualTo, metadataFieldName);
		}
		else if (filter instanceof IsIn isIn) {
			return mapIn(isIn, metadataFieldName);
		}
		else if (filter instanceof IsNotIn isNotIn) {
			return mapNotIn(isNotIn, metadataFieldName);
		}
		else if (filter instanceof And and) {
			return mapAnd(and, metadataFieldName);
		}
		else if (filter instanceof Not not) {
			return mapNot(not, metadataFieldName);
		}
		else if (filter instanceof Or or) {
			return mapOr(or, metadataFieldName);
		}
		else {
			throw new UnsupportedOperationException("Unsupported filter type: " + filter.getClass().getName());
		}
	}

	/**
	 * 映射字符串包含过滤条件（LIKE 操作）
	 *
	 * @param containsString    包含字符串过滤器
	 * @param metadataFieldName 元数据字段名称
	 * @return LIKE 表达式
	 */
	private static String mapContains(ContainsString containsString, String metadataFieldName) {
		return format("%s LIKE %s", formatKey(containsString.key(), metadataFieldName),
				formatValue("%" + containsString.comparisonValue() + "%"));
	}

	/**
	 * 映射等于过滤条件
	 *
	 * @param isEqualTo         等于过滤器
	 * @param metadataFieldName 元数据字段名称
	 * @return 等于表达式
	 */
	private static String mapEqual(IsEqualTo isEqualTo, String metadataFieldName) {
		return format("%s == %s", formatKey(isEqualTo.key(), metadataFieldName),
				formatValue(isEqualTo.comparisonValue()));
	}

	/**
	 * 映射不等于过滤条件
	 *
	 * @param isNotEqualTo      不等于过滤器
	 * @param metadataFieldName 元数据字段名称
	 * @return 不等于表达式
	 */
	private static String mapNotEqual(IsNotEqualTo isNotEqualTo, String metadataFieldName) {
		return format("%s != %s", formatKey(isNotEqualTo.key(), metadataFieldName),
				formatValue(isNotEqualTo.comparisonValue()));
	}

	/**
	 * 映射大于过滤条件
	 *
	 * @param isGreaterThan     大于过滤器
	 * @param metadataFieldName 元数据字段名称
	 * @return 大于表达式
	 */
	private static String mapGreaterThan(IsGreaterThan isGreaterThan, String metadataFieldName) {
		return format("%s > %s", formatKey(isGreaterThan.key(), metadataFieldName),
				formatValue(isGreaterThan.comparisonValue()));
	}

	/**
	 * 映射大于等于过滤条件
	 *
	 * @param isGreaterThanOrEqualTo 大于等于过滤器
	 * @param metadataFieldName      元数据字段名称
	 * @return 大于等于表达式
	 */
	private static String mapGreaterThanOrEqual(IsGreaterThanOrEqualTo isGreaterThanOrEqualTo,
			String metadataFieldName) {
		return format("%s >= %s", formatKey(isGreaterThanOrEqualTo.key(), metadataFieldName),
				formatValue(isGreaterThanOrEqualTo.comparisonValue()));
	}

	/**
	 * 映射小于过滤条件
	 *
	 * @param isLessThan        小于过滤器
	 * @param metadataFieldName 元数据字段名称
	 * @return 小于表达式
	 */
	private static String mapLessThan(IsLessThan isLessThan, String metadataFieldName) {
		return format("%s < %s", formatKey(isLessThan.key(), metadataFieldName),
				formatValue(isLessThan.comparisonValue()));
	}

	/**
	 * 映射小于等于过滤条件
	 *
	 * @param isLessThanOrEqualTo 小于等于过滤器
	 * @param metadataFieldName   元数据字段名称
	 * @return 小于等于表达式
	 */
	private static String mapLessThanOrEqual(IsLessThanOrEqualTo isLessThanOrEqualTo, String metadataFieldName) {
		return format("%s <= %s", formatKey(isLessThanOrEqualTo.key(), metadataFieldName),
				formatValue(isLessThanOrEqualTo.comparisonValue()));
	}

	/**
	 * 映射 IN 过滤条件
	 *
	 * @param isIn              IN 过滤器
	 * @param metadataFieldName 元数据字段名称
	 * @return IN 表达式
	 */
	private static String mapIn(IsIn isIn, String metadataFieldName) {
		return format("%s in %s", formatKey(isIn.key(), metadataFieldName), formatValues(isIn.comparisonValues()));
	}

	/**
	 * 映射 NOT IN 过滤条件
	 *
	 * @param isNotIn           NOT IN 过滤器
	 * @param metadataFieldName 元数据字段名称
	 * @return NOT IN 表达式
	 */
	private static String mapNotIn(IsNotIn isNotIn, String metadataFieldName) {
		return format("%s not in %s", formatKey(isNotIn.key(), metadataFieldName),
				formatValues(isNotIn.comparisonValues()));
	}

	/**
	 * 映射 AND 逻辑过滤条件
	 *
	 * @param and               AND 过滤器
	 * @param metadataFieldName 元数据字段名称
	 * @return AND 表达式
	 */
	private static String mapAnd(And and, String metadataFieldName) {
		return format("%s and %s", map(and.left(), metadataFieldName), map(and.right(), metadataFieldName));
	}

	/**
	 * 映射 NOT 逻辑过滤条件
	 *
	 * @param not               NOT 过滤器
	 * @param metadataFieldName 元数据字段名称
	 * @return NOT 表达式
	 */
	private static String mapNot(Not not, String metadataFieldName) {
		return format("not(%s)", map(not.expression(), metadataFieldName));
	}

	/**
	 * 映射 OR 逻辑过滤条件
	 *
	 * @param or                OR 过滤器
	 * @param metadataFieldName 元数据字段名称
	 * @return OR 表达式（带括号）
	 */
	private static String mapOr(Or or, String metadataFieldName) {
		return format("(%s or %s)", map(or.left(), metadataFieldName), map(or.right(), metadataFieldName));
	}

	/**
	 * 格式化元数据键名
	 * <p>
	 * 将键名转换为 Milvus JSON 字段访问格式：metadata["key"]
	 * </p>
	 *
	 * @param key               键名
	 * @param metadataFieldName 元数据字段名称
	 * @return 格式化后的键名表达式
	 */
	private static String formatKey(String key, String metadataFieldName) {
		return metadataFieldName + "[\"" + key + "\"]";
	}

	/**
	 * 格式化值
	 * <p>
	 * 根据值的类型进行相应的格式化：
	 * <ul>
	 *     <li>字符串：添加双引号并转义内部双引号</li>
	 *     <li>UUID：转换为字符串并添加双引号</li>
	 *     <li>其他类型：直接转换为字符串</li>
	 * </ul>
	 * </p>
	 *
	 * @param value 要格式化的值
	 * @return 格式化后的值字符串
	 */
	private static String formatValue(Object value) {
		if (value instanceof String stringValue) {
			// 转义双引号
			final String escapedValue = stringValue.replace("\"", "\\\"");
			return "\"" + escapedValue + "\"";
		}
		else if (value instanceof UUID) {
			return "\"" + value + "\"";
		}
		else {
			return value.toString();
		}
	}

	/**
	 * 格式化值集合
	 * <p>
	 * 将集合中的每个值格式化后返回列表
	 * </p>
	 *
	 * @param values 值集合
	 * @return 格式化后的值列表
	 */
	protected static List<String> formatValues(Collection<?> values) {
		return values.stream().map(MilvusMetadataFilterMapper::formatValue).collect(toList());
	}

}
