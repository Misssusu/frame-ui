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

import com.google.gson.JsonObject;
import dev.langchain4j.internal.Utils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 数据生成工具类
 * <p>
 * 提供生成默认数据的实用方法，用于处理没有提供相应数据时的默认值填充
 * </p>
 *
 * @author frame
 * @since 2024/12/01
 */
class Generator {

	/**
	 * 生成指定数量的随机 UUID
	 * <p>
	 * 用于为没有指定 ID 的嵌入向量生成唯一标识符
	 * </p>
	 *
	 * @param size 需要生成的 UUID 数量
	 * @return 随机 UUID 列表
	 */
	static List<String> generateRandomIds(int size) {
		List<String> ids = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			ids.add(Utils.randomUUID());
		}
		return ids;
	}

	/**
	 * 生成指定数量的空字符串列表
	 * <p>
	 * 用于在没有提供 TextSegment 时作为文本字段的默认值
	 * </p>
	 *
	 * @param size 需要生成的空字符串数量
	 * @return 空字符串列表
	 */
	static List<String> generateEmptyScalars(int size) {
		String[] arr = new String[size];
		Arrays.fill(arr, "");
		return Arrays.asList(arr);
	}

	/**
	 * 生成指定数量的空 JSON 对象列表
	 * <p>
	 * 用于在没有提供元数据时作为元数据字段的默认值
	 * </p>
	 *
	 * @param size 需要生成的空 JSON 对象数量
	 * @return 空 JsonObject 列表
	 */
	static List<JsonObject> generateEmptyJsons(int size) {
		List<JsonObject> list = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			list.add(new JsonObject());
		}
		return list;
	}

}
