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

import java.util.SortedMap;
import java.util.TreeMap;

/**
 * 稀疏嵌入向量
 * <p>
 * 表示稀疏向量数据结构，用于存储高维稀疏表示（如 BM25、TF-IDF 等）。
 * 稀疏向量只存储非零元素，通过索引-值对的形式表示，相比稠密向量更加节省存储空间。
 * </p>
 * <p>
 * 主要用于：
 * <ul>
 *     <li>关键词检索（BM25）</li>
 *     <li>混合搜索中的稀疏向量部分</li>
 *     <li>自定义稀疏嵌入模型的输出</li>
 * </ul>
 * </p>
 *
 * @author frame
 * @since 2024/12/01
 */
public class SparseEmbedding {

	/**
	 * 非零元素的索引数组
	 * <p>
	 * 表示稀疏向量中非零元素的位置（维度索引）
	 * </p>
	 */
	private final long[] indices;

	/**
	 * 非零元素的值数组
	 * <p>
	 * 与 indices 一一对应，表示每个非零位置的值（权重）
	 * </p>
	 */
	private final float[] values;

	/**
	 * 构造稀疏嵌入向量
	 *
	 * @param indices 非零元素的索引数组
	 * @param values  非零元素的值数组
	 * @throws IllegalArgumentException 当 indices 和 values 长度不一致时抛出
	 */
	public SparseEmbedding(long[] indices, float[] values) {
		if (indices.length != values.length) {
			throw new IllegalArgumentException("the length of indices and values must be the same");
		}
		this.indices = indices;
		this.values = values;
	}

	/**
	 * 获取非零元素的索引数组
	 *
	 * @return 索引数组
	 */
	public long[] getIndices() {
		return indices;
	}

	/**
	 * 获取非零元素的值数组
	 *
	 * @return 值数组
	 */
	public float[] getValues() {
		return values;
	}

	/**
	 * 将稀疏向量转换为有序映射
	 * <p>
	 * 返回一个 SortedMap，键为索引（Long），值为权重（Float）。
	 * 这种格式便于与 Milvus 的 SparseFloatVec 数据类型交互。
	 * </p>
	 *
	 * @return 有序的索引-值映射
	 */
	public SortedMap<Long, Float> vectorAsSortedMap() {
		SortedMap<Long, Float> vector = new TreeMap<>();
		for (int i = 0; i < indices.length; i++) {
			vector.put(indices[i], values[i]);
		}
		return vector;
	}

}
