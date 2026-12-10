package com.shiwensoft.frame.aigc.support.provider;

import cn.hutool.cache.Cache;
import cn.hutool.cache.CacheUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import dev.langchain4j.store.memory.chat.InMemoryChatMemoryStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Objects;

/**
 * 聊天记忆管理提供者
 * <p>
 * 实现ChatMemoryProvider接口，负责管理聊天会话的历史记忆 使用LRU缓存策略存储每个会话的聊天记忆，避免内存溢出 支持根据配置调整会话历史窗口大小
 *
 * @author frame
 * @date 2024/09/26
 */
@Service
@RequiredArgsConstructor
public class ChatMemoryAdvisorProvider implements ChatMemoryProvider {

    /**
     * 聊天记忆LRU缓存 使用缓存策略管理会话记忆，最大支持1024000个会话
     */
    private final static Cache<String, ChatMemory> chatMemoryMap = CacheUtil.newLRUCache(1024 * 1000);

    private static final ChatMemoryStore chatMemoryStore = new InMemoryChatMemoryStore();

    /**
     * AI知识库配置属性
     */
    private final AiKnowledgeProperties aiKnowledgeProperties;

    /**
     * 获取指定会话的聊天记忆 如果记忆不存在，则创建新的聊天记忆实例
     *
     * @param memoryId 会话ID
     * @return 聊天记忆实例
     */
    @Override
    public ChatMemory get(Object memoryId) {
        ChatMemory chatMemory = chatMemoryMap.get(memoryId.toString());

        if (Objects.isNull(chatMemory)) {
            chatMemory = FrameMessageWindowChatMemoryImpl.builder()
                    .id(memoryId.toString())
                    .chatMemoryStore(chatMemoryStore)
                    .maxMessages(aiKnowledgeProperties.getChatHistoryWindowSize())
                    .build();
            chatMemoryMap.put(memoryId.toString(), chatMemory);
        }

        return chatMemory;
    }

    /**
     * 清除与指定会话ID关联的所有聊天记忆
     * <p>
     * AI Flow 节点使用带前缀的 key 存储记忆（如 "aiflow_llm" + conversationId），
     * 此方法清除直接 key 和所有 AI Flow 节点前缀 key 对应的记忆
     *
     * @param conversationId 会话ID
     */
    public void clearByConversationId(String conversationId) {
        if (StrUtil.isBlank(conversationId)) {
            return;
        }

        clearSingleMemory(conversationId);
        clearSingleMemory(AiFlowNodeConstants.LLM + conversationId);
        clearSingleMemory(AiFlowNodeConstants.RAG + conversationId);
        clearSingleMemory(AiFlowNodeConstants.MCP + conversationId);
        clearSingleMemory(AiFlowNodeConstants.STRUCTURED + conversationId);
        clearSingleMemory(AiFlowNodeConstants.QUESTION + conversationId);
        clearSingleMemory(AiFlowNodeConstants.SKILLS + conversationId);
    }

    /**
     * 清除并移除缓存中指定 key 的聊天记忆
     *
     * @param key 记忆缓存 key
     */
    private static void clearSingleMemory(String key) {
        chatMemoryStore.deleteMessages(key);
        ChatMemory memory = chatMemoryMap.get(key);
        if (memory != null) {
            memory.clear();
            chatMemoryMap.remove(key);
        }
    }

}
