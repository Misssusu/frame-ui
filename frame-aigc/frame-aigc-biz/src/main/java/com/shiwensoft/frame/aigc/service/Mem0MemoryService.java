package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;

/**
 * mem0 长期记忆服务。
 *
 * @author frame
 * @date 2026/05/04
 */
public interface Mem0MemoryService {

    /**
     * 根据当前聊天消息召回并渲染长期记忆提示词。
     *
     * @param chatMessageDTO 聊天消息
     * @return 长期记忆提示词
     */
    String renderMemoryPrompt(ChatMessageDTO chatMessageDTO);

    /**
     * 将本轮用户问题和 AI 回答写入长期记忆。
     *
     * @param chatMessageDTO  聊天消息
     * @param assistantAnswer AI 回答
     */
    void remember(ChatMessageDTO chatMessageDTO, String assistantAnswer);

}
