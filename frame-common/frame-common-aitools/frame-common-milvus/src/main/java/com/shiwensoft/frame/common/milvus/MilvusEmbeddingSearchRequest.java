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

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.filter.Filter;

import java.util.Objects;

import static dev.langchain4j.internal.Utils.getOrDefault;

/**
 * Milvus 嵌入向量搜索请求
 * <p>
 * 扩展了 LangChain4j 的 {@link EmbeddingSearchRequest}，增加了 Milvus 特有的功能：
 * <ul>
 *     <li>支持稀疏向量搜索</li>
 *     <li>支持混合搜索（稠密 + 稀疏）</li>
 *     <li>支持 Milvus 内置 BM25 自动生成稀疏向量</li>
 * </ul>
 * </p>
 *
 * @author frame
 * @since 2024/12/01
 */
public class MilvusEmbeddingSearchRequest extends EmbeddingSearchRequest {

	/**
	 * 稀疏嵌入向量
	 * <p>
	 * 用于 SPARSE 或 HYBRID 搜索模式，当用户提供预计算的稀疏向量时使用
	 * </p>
	 */
	private final SparseEmbedding sparseEmbedding;

	/**
	 * 搜索模式
	 * <p>
	 * 可选值：DENSE（默认）、SPARSE、HYBRID
	 * </p>
	 */
	private final MilvusEmbeddingSearchMode searchMode;

	/**
	 * 稀疏查询文本
	 * <p>
	 * 当 sparseEmbedding 为 null 且 searchMode 为 SPARSE 或 HYBRID 时使用。
	 * Milvus 会使用内置 BM25 函数自动将此文本转换为稀疏向量。
	 * </p>
	 */
	private final String sparseQueryText;

	/**
	 * 构造 Milvus 嵌入搜索请求
	 *
	 * @param queryEmbedding  稠密查询向量
	 * @param sparseEmbedding 稀疏查询向量（可选）
	 * @param sparseQueryText 稀疏查询文本（当 sparseEmbedding 为 null 时使用）
	 * @param maxResults      最大返回结果数
	 * @param minScore        最小相似度分数阈值
	 * @param filter          元数据过滤条件
	 * @param searchMode      搜索模式
	 */
	public MilvusEmbeddingSearchRequest(Embedding queryEmbedding, SparseEmbedding sparseEmbedding,
			String sparseQueryText, Integer maxResults, Double minScore, Filter filter,
			MilvusEmbeddingSearchMode searchMode) {
		super(queryEmbedding, maxResults, minScore, filter);
		this.sparseEmbedding = sparseEmbedding;
		this.sparseQueryText = sparseQueryText;
		this.searchMode = getOrDefault(searchMode, MilvusEmbeddingSearchMode.DENSE);
	}

	/**
	 * 创建 Milvus 搜索请求构建器
	 *
	 * @return 构建器实例
	 */
	public static MilvusEmbeddingSearchRequestBuilder milvusBuilder() {
		return new MilvusEmbeddingSearchRequestBuilder();
	}

	@Override
	public boolean equals(final Object o) {
		if (o == this) {
			return true;
		}
		if (!(o instanceof MilvusEmbeddingSearchRequest other)) {
			return false;
		}
		return super.equals(other) && Objects.equals(this.sparseEmbedding, other.sparseEmbedding)
				&& Objects.equals(this.sparseQueryText, other.sparseQueryText) && this.searchMode == other.searchMode;
	}

	@Override
	public int hashCode() {
		return Objects.hash(super.hashCode(), sparseEmbedding, sparseQueryText, searchMode);
	}

	/**
	 * 获取搜索模式
	 *
	 * @return 搜索模式
	 */
	public MilvusEmbeddingSearchMode searchMode() {
		return searchMode;
	}

	/**
	 * 获取稀疏嵌入向量
	 *
	 * @return 稀疏嵌入向量，如果未设置则返回 null
	 */
	public SparseEmbedding sparseEmbedding() {
		return sparseEmbedding;
	}

	/**
	 * 获取稀疏查询文本
	 *
	 * @return 稀疏查询文本，如果未设置则返回 null
	 */
	public String sparseQueryText() {
		return sparseQueryText;
	}

	/**
	 * Milvus 嵌入搜索请求构建器
	 * <p>
	 * 使用流式 API 构建 {@link MilvusEmbeddingSearchRequest}
	 * </p>
	 */
	public static class MilvusEmbeddingSearchRequestBuilder {

		private Embedding queryEmbedding;

		private SparseEmbedding sparseEmbedding;

		private Integer maxResults;

		private Double minScore;

		private Filter filter;

		private MilvusEmbeddingSearchMode searchMode;

		private String sparseQueryText;

		MilvusEmbeddingSearchRequestBuilder() {
		}

		/**
		 * 设置稠密查询向量
		 *
		 * @param queryEmbedding 稠密查询向量
		 * @return 构建器实例
		 */
		public MilvusEmbeddingSearchRequestBuilder queryEmbedding(Embedding queryEmbedding) {
			this.queryEmbedding = queryEmbedding;
			return this;
		}

		/**
		 * 设置最大返回结果数
		 *
		 * @param maxResults 最大返回结果数
		 * @return 构建器实例
		 */
		public MilvusEmbeddingSearchRequestBuilder maxResults(Integer maxResults) {
			this.maxResults = maxResults;
			return this;
		}

		/**
		 * 设置最小相似度分数阈值
		 *
		 * @param minScore 最小分数阈值
		 * @return 构建器实例
		 */
		public MilvusEmbeddingSearchRequestBuilder minScore(Double minScore) {
			this.minScore = minScore;
			return this;
		}

		/**
		 * 设置元数据过滤条件
		 *
		 * @param filter 过滤条件
		 * @return 构建器实例
		 */
		public MilvusEmbeddingSearchRequestBuilder filter(Filter filter) {
			this.filter = filter;
			return this;
		}

		/**
		 * 设置搜索模式
		 *
		 * @param searchMode 搜索模式（DENSE、SPARSE 或 HYBRID）
		 * @return 构建器实例
		 */
		public MilvusEmbeddingSearchRequestBuilder searchMode(MilvusEmbeddingSearchMode searchMode) {
			this.searchMode = searchMode;
			return this;
		}

		/**
		 * 设置稀疏嵌入向量
		 *
		 * @param sparseEmbedding 预计算的稀疏嵌入向量
		 * @return 构建器实例
		 */
		public MilvusEmbeddingSearchRequestBuilder sparseEmbedding(SparseEmbedding sparseEmbedding) {
			this.sparseEmbedding = sparseEmbedding;
			return this;
		}

		/**
		 * 设置稀疏查询文本
		 * <p>
		 * 当不提供 sparseEmbedding 时，Milvus 会使用 BM25 函数自动将此文本转换为稀疏向量
		 * </p>
		 *
		 * @param sparseQueryText 查询文本
		 * @return 构建器实例
		 */
		public MilvusEmbeddingSearchRequestBuilder sparseQueryText(String sparseQueryText) {
			this.sparseQueryText = sparseQueryText;
			return this;
		}

		/**
		 * 构建 Milvus 嵌入搜索请求
		 *
		 * @return 搜索请求实例
		 */
		public MilvusEmbeddingSearchRequest build() {
			return new MilvusEmbeddingSearchRequest(this.queryEmbedding, this.sparseEmbedding, this.sparseQueryText,
					this.maxResults, this.minScore, this.filter, this.searchMode);
		}

	}

}
