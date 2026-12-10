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
 * Milvus 集合字段定义
 * <p>
 * 定义了 Milvus 集合中各个字段的名称，包括：
 * <ul>
 *     <li>ID 字段：存储文档的唯一标识符</li>
 *     <li>文本字段：存储原始文本内容</li>
 *     <li>元数据字段：存储附加的键值对信息</li>
 *     <li>稠密向量字段：存储稠密嵌入向量</li>
 *     <li>稀疏向量字段：存储稀疏嵌入向量（用于 BM25 或自定义稀疏检索）</li>
 * </ul>
 * </p>
 *
 * @author frame
 * @since 2024/12/01
 */
class FieldDefinition {

	/**
	 * ID 字段名称，用于存储文档的唯一标识符（通常为 UUID）
	 */
	private final String idFieldName;

	/**
	 * 文本字段名称，用于存储原始文本内容
	 */
	private final String textFieldName;

	/**
	 * 元数据字段名称，用于存储 JSON 格式的附加信息
	 */
	private final String metadataFieldName;

	/**
	 * 稠密向量字段名称，用于存储稠密嵌入向量（FloatVector）
	 */
	private final String vectorFieldName;

	/**
	 * 稀疏向量字段名称，用于存储稀疏嵌入向量（SparseFloatVector）
	 */
	private final String sparseVectorFieldName;

	/**
	 * 构造字段定义
	 *
	 * @param idFieldName           ID 字段名称
	 * @param textFieldName         文本字段名称
	 * @param metadataFieldName     元数据字段名称
	 * @param vectorFieldName       稠密向量字段名称
	 * @param sparseVectorFieldName 稀疏向量字段名称
	 */
	public FieldDefinition(String idFieldName, String textFieldName, String metadataFieldName, String vectorFieldName,
			String sparseVectorFieldName) {
		this.idFieldName = idFieldName;
		this.textFieldName = textFieldName;
		this.metadataFieldName = metadataFieldName;
		this.vectorFieldName = vectorFieldName;
		this.sparseVectorFieldName = sparseVectorFieldName;
	}

	/**
	 * 获取 ID 字段名称
	 *
	 * @return ID 字段名称
	 */
	public String getIdFieldName() {
		return idFieldName;
	}

	/**
	 * 获取文本字段名称
	 *
	 * @return 文本字段名称
	 */
	public String getTextFieldName() {
		return textFieldName;
	}

	/**
	 * 获取元数据字段名称
	 *
	 * @return 元数据字段名称
	 */
	public String getMetadataFieldName() {
		return metadataFieldName;
	}

	/**
	 * 获取稠密向量字段名称
	 *
	 * @return 稠密向量字段名称
	 */
	public String getVectorFieldName() {
		return vectorFieldName;
	}

	/**
	 * 获取稀疏向量字段名称
	 *
	 * @return 稀疏向量字段名称
	 */
	public String getSparseVectorFieldName() {
		return sparseVectorFieldName;
	}

}
