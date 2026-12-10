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

import dev.langchain4j.exception.LangChain4jException;

/**
 * Milvus 请求失败异常
 * <p>
 * 当与 Milvus 向量数据库交互过程中发生错误时抛出此异常。
 * 继承自 LangChain4j 的异常基类，便于统一处理 AI 相关的异常。
 * </p>
 *
 * @author frame
 * @since 2024/12/01
 */
class RequestToMilvusFailedException extends LangChain4jException {

	/**
	 * 构造 Milvus 请求失败异常
	 *
	 * @param message 错误信息
	 */
	public RequestToMilvusFailedException(String message) {
		super(message);
	}

	/**
	 * 构造 Milvus 请求失败异常（带原因）
	 *
	 * @param message 错误信息
	 * @param cause   原始异常
	 */
	public RequestToMilvusFailedException(String message, Throwable cause) {
		super(message, cause);
	}

}
