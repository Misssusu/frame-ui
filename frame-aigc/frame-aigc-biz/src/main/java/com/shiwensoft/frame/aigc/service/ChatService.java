package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import reactor.core.publisher.Flux;

/**
 * AI对话交互服务接口 提供用户与AI助手的对话管理功能，包括会话保持、上下文记忆等
 *
 * @author frame
 * @date 2024/3/20
 */
public interface ChatService {

	/**
	 * 获取聊天消息列表 以流式方式返回指定会话的历史消息记录
	 * @param key 会话标识符
	 * @return 返回响应式流对象，包含历史消息列表
	 */
	Flux<AiMessageResultDTO> chatList(Long key);

	/**
	 * 保存会话连接参数 初始化或更新会话配置，包括模型选择、参数设置等
	 * @param chatMessageDTO 聊天消息配置对象，包含会话参数和初始消息
	 * @return 返回会话记录ID字符串，用于后续的对话交互
	 */
	R<String> saveConnectionParams(ChatMessageDTO chatMessageDTO);

	/**
	 * 保存内部会话连接参数 用显式用户上下文初始化会话，适用于后台通道调用
	 * @param chatMessageDTO 聊天消息配置对象，包含会话参数和初始消息
	 * @param userId PIGX 用户 ID
	 * @param username PIGX 用户名
	 * @param tenantId 租户 ID
	 * @return 返回会话记录ID，用于后续的对话交互
	 */
	R<Long> saveInternalConnectionParams(ChatMessageDTO chatMessageDTO, Long userId, String username, Long tenantId);

	/**
	 * 清除会话记忆 删除指定会话的上下文记忆，重置对话状态
	 * @param id 会话标识符
	 * @return 清除操作是否成功
	 */
	boolean clearMemory(String id);

}
