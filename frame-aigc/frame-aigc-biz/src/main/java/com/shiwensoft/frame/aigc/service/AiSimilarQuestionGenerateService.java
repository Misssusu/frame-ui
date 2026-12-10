package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;

import java.util.List;

/**
 * AI相似问题生成服务
 *
 * @author frame
 * @date 2026/06/07
 */
public interface AiSimilarQuestionGenerateService {

	/**
	 * 异步生成AI问数相似问题
	 * @param chatMessageDTO 聊天消息
	 * @param tableSchema 表结构信息
	 */
	void generateDatabaseSimilarQuestions(ChatMessageDTO chatMessageDTO, String tableSchema);

	/**
	 * 异步生成RAG相似问题
	 * @param chatMessageDTO 聊天消息
	 * @param retrievedContents 检索内容
	 */
	void generateSimilarQuestions(ChatMessageDTO chatMessageDTO, List<String> retrievedContents);

	/**
	 * 获取相似问题
	 * @param messageKey 消息唯一标识
	 * @return 相似问题列表，未生成完成时返回null
	 */
	List<String> getSimilarQuestions(String messageKey);

}
