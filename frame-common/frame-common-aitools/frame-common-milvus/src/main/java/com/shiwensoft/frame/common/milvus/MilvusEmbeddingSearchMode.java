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

/**
 * Milvus 嵌入向量搜索模式枚举
 * <p>
 * 定义了三种向量搜索模式：
 * <ul>
 *     <li>DENSE - 稠密向量搜索：使用语义嵌入向量进行相似度搜索</li>
 *     <li>SPARSE - 稀疏向量搜索：使用稀疏向量（如 BM25）进行关键词匹配搜索</li>
 *     <li>HYBRID - 混合搜索：同时使用稠密和稀疏向量，通过排序融合器合并结果</li>
 * </ul>
 * </p>
 *
 * @author frame
 * @since 2024/12/01
 */
public enum MilvusEmbeddingSearchMode {

	/**
	 * 稠密向量搜索模式
	 * <p>
	 * 使用稠密嵌入向量（如 OpenAI embedding）进行语义相似度搜索。
	 * 适用于需要理解文本语义含义的场景。
	 * </p>
	 */
	DENSE,

	/**
	 * 稀疏向量搜索模式
	 * <p>
	 * 使用稀疏向量进行搜索，可以是：
	 * <ul>
	 *     <li>Milvus 内置 BM25 自动生成的稀疏向量</li>
	 *     <li>用户自定义的稀疏嵌入向量</li>
	 * </ul>
	 * 适用于关键词精确匹配的场景。
	 * </p>
	 */
	SPARSE,

	/**
	 * 混合搜索模式
	 * <p>
	 * 同时使用稠密向量和稀疏向量进行搜索，通过 Ranker（如 RRF）融合两种搜索的结果。
	 * 结合了语义理解和关键词匹配的优势，通常能获得更好的搜索效果。
	 * </p>
	 */
	HYBRID

}
