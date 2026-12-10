package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import reactor.core.publisher.Flux;

/**
 * Chat to File 服务
 *
 * @author frame
 * @date 2026/04/09
 */
public interface ChatToFileService {

    /**
     * 基于用户上传文件进行问答
     *
     * @param chatMessageDTO 聊天消息
     * @return 流式回答
     */
    Flux<AiMessageResultDTO> chatFile(ChatMessageDTO chatMessageDTO);

    /**
     * 基于用户上传图片进行视觉问答
     *
     * @param chatMessageDTO 聊天消息
     * @return 流式回答
     */
    Flux<AiMessageResultDTO> chatImage(ChatMessageDTO chatMessageDTO);

}
