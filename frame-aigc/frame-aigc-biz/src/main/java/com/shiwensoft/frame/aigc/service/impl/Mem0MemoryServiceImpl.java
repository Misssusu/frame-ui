package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.config.properties.MemoryProperties;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.service.AiMem0AssistantService;
import com.shiwensoft.frame.aigc.service.Mem0MemoryService;
import com.shiwensoft.frame.aigc.support.evermind.EvermindMemoryClient;
import com.shiwensoft.frame.aigc.support.mem0.dto.request.MemoryAddRequest;
import com.shiwensoft.frame.aigc.support.mem0.dto.request.MemorySearchRequest;
import com.shiwensoft.frame.aigc.support.mem0.dto.response.Mem0MemoryDTO;
import com.shiwensoft.frame.aigc.support.mem0.dto.response.MemorySearchResponse;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.MEM0_MEMORY_PROMPT;

/**
 * 长期记忆服务实现。
 *
 * @author frame
 * @date 2026/06/26
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Mem0MemoryServiceImpl implements Mem0MemoryService {

    /**
     * 记忆来源标识，用于标记记忆来自聊天场景。
     */
    private static final String SOURCE_CHAT = "chat";

    /**
     * mem0 AI assistant 服务提供者。
     */
    private final ObjectProvider<AiMem0AssistantService> aiMem0AssistantServiceProvider;

    /**
     * Evermind 长期记忆服务提供者。
     */
    private final ObjectProvider<EvermindMemoryClient> evermindMemoryClientProvider;

    /**
     * AI 知识库配置属性。
     */
    private final AiKnowledgeProperties aiKnowledgeProperties;

    @Override
    public String renderMemoryPrompt(ChatMessageDTO chatMessageDTO) {
        if (!available(chatMessageDTO) || StrUtil.isBlank(chatMessageDTO.getContent())) {
            return StrUtil.EMPTY;
        }
        List<String> memories = searchCurrentUserMemoryTexts(chatMessageDTO, chatMessageDTO.getContent(),
                aiKnowledgeProperties.getMemory().getMaxResults());
        if (CollUtil.isEmpty(memories)) {
            return StrUtil.EMPTY;
        }
        String memoryText = memories.stream()
                .filter(StrUtil::isNotBlank)
                .map(memory -> "- " + memory)
                .reduce((left, right) -> left + StrUtil.LF + right)
                .orElse(StrUtil.EMPTY);
        if (StrUtil.isBlank(memoryText)) {
            return StrUtil.EMPTY;
        }
        try {
            return PromptBuilder.render(MEM0_MEMORY_PROMPT, Map.of("memories", memoryText));
        } catch (Exception exception) {
            return handleFailure("render-prompt", exception, StrUtil.EMPTY);
        }
    }

    @Override
    public void remember(ChatMessageDTO chatMessageDTO, String assistantAnswer) {
        if (!available(chatMessageDTO) || StrUtil.isBlank(chatMessageDTO.getContent())
                || StrUtil.isBlank(assistantAnswer)) {
            return;
        }
        try {
            String memoryUserId = currentMemoryUserId(chatMessageDTO);
            if (isEvermindProvider()) {
                EvermindMemoryClient evermindMemoryClient = evermindMemoryClientProvider.getObject();
                evermindMemoryClient.addMemory(memoryUserId, chatMessageDTO.getConversationId(),
                        chatMessageDTO.getContent(), assistantAnswer);
                if (aiKnowledgeProperties.getMemory().getEvermind().isFlushAfterWrite()) {
                    evermindMemoryClient.flush(memoryUserId, chatMessageDTO.getConversationId());
                }
                return;
            }
            MemoryAddRequest request = new MemoryAddRequest();
            request.setUserId(memoryUserId);
            request.setMetadata(Map.of("tenantId", String.valueOf(resolveTenantId(chatMessageDTO)), "userId",
                    String.valueOf(chatMessageDTO.getExtDetails().getUserId()), "username",
                    StrUtil.nullToEmpty(chatMessageDTO.getConversationId()), "recordId",
                    String.valueOf(chatMessageDTO.getMessageKey()), "datasetId",
                    String.valueOf(chatMessageDTO.getDatasetId()), "source", SOURCE_CHAT));
            request.setMessages(List.of(new MemoryAddRequest.Message("user", chatMessageDTO.getContent()),
                    new MemoryAddRequest.Message("assistant", assistantAnswer)));
            aiMem0AssistantServiceProvider.getObject().addMemory(request);
        } catch (Exception exception) {
            handleFailure("remember", exception, null);
        }
    }

    /**
     * 检查长期记忆服务是否可用。
     *
     * @param chatMessageDTO 聊天消息
     * @return 可用返回 true，否则返回 false
     */
    private boolean available(ChatMessageDTO chatMessageDTO) {
        return aiKnowledgeProperties.getMemory().isEnabled()
                && memoryClientAvailable()
                && StrUtil.isNotBlank(currentMemoryUserId(chatMessageDTO));
    }

    /**
     * 搜索当前用户的长期记忆。
     *
     * @param chatMessageDTO 聊天消息
     * @param query          搜索查询文本
     * @param pageSize       返回结果数量
     * @return 记忆文本列表，失败或无结果时返回空列表
     */
    private List<String> searchCurrentUserMemoryTexts(ChatMessageDTO chatMessageDTO, String query, Integer pageSize) {
        if (!available(chatMessageDTO) || StrUtil.isBlank(query)) {
            return List.of();
        }
        try {
            String memoryUserId = currentMemoryUserId(chatMessageDTO);
            if (isEvermindProvider()) {
                return evermindMemoryClientProvider.getObject().searchMemory(memoryUserId, query,
                        resolvePageSize(pageSize));
            }
            MemorySearchRequest request = new MemorySearchRequest();
            request.setQuery(query);
            request.setTopK(resolvePageSize(pageSize));
            request.setFilters(Map.of("user_id", memoryUserId));
            return toMemoryTextList(aiMem0AssistantServiceProvider.getObject().searchMemory(request));
        } catch (Exception exception) {
            return handleFailure("search", exception, List.of());
        }
    }

    /**
     * 获取当前用户的长期记忆用户标识。
     * <p>
     * 格式为 "tenantId:userId"，用于隔离不同租户和用户的记忆。
     *
     * @param chatMessageDTO 聊天消息
     * @return 长期记忆用户标识，无法确定时返回 null
     */
    private String currentMemoryUserId(ChatMessageDTO chatMessageDTO) {
        if (Objects.isNull(chatMessageDTO) || Objects.isNull(chatMessageDTO.getExtDetails())
                || Objects.isNull(chatMessageDTO.getExtDetails().getUserId())) {
            return null;
        }
        Long tenantId = resolveTenantId(chatMessageDTO);
        if (Objects.isNull(tenantId)) {
            return null;
        }
        return tenantId + ":" + chatMessageDTO.getExtDetails().getUserId();
    }

    /**
     * 解析租户 ID。
     * <p>
     * 优先从 chatMessageDTO.extDetails.tenantId 获取，其次从 chatMessageDTO.tenantId 获取，最后从线程上下文获取。
     *
     * @param chatMessageDTO 聊天消息
     * @return 租户 ID，无法确定时返回 null
     */
    private Long resolveTenantId(ChatMessageDTO chatMessageDTO) {
        if (Objects.nonNull(chatMessageDTO) && Objects.nonNull(chatMessageDTO.getExtDetails())
                && Objects.nonNull(chatMessageDTO.getExtDetails().getTenantId())) {
            return chatMessageDTO.getExtDetails().getTenantId();
        }
        if (Objects.nonNull(chatMessageDTO) && Objects.nonNull(chatMessageDTO.getTenantId())) {
            return chatMessageDTO.getTenantId();
        }
        return TenantContextHolder.getTenantId();
    }

    /**
     * 解析分页大小。
     *
     * @param pageSize 指定的分页大小
     * @return 有效的分页大小，无效时返回配置的默认值
     */
    private int resolvePageSize(Integer pageSize) {
        if (Objects.nonNull(pageSize) && pageSize > 0) {
            return pageSize;
        }
        return aiKnowledgeProperties.getMemory().getMaxResults();
    }

    /**
     * 将 mem0 搜索响应转换为记忆文本列表。
     *
     * @param response 搜索响应
     * @return 记忆文本列表，响应为空时返回空列表
     */
    private List<String> toMemoryTextList(MemorySearchResponse response) {
        if (Objects.isNull(response) || CollUtil.isEmpty(response.getResults())) {
            return List.of();
        }
        return response.getResults().stream()
                .map(Mem0MemoryDTO::getMemory)
                .filter(StrUtil::isNotBlank)
                .toList();
    }

    /**
     * 当前配置的长期记忆客户端是否可用。
     *
     * @return 可用返回 true，否则返回 false
     */
    private boolean memoryClientAvailable() {
        if (isMem0Provider()) {
            return Objects.nonNull(aiMem0AssistantServiceProvider.getIfAvailable());
        }
        if (isEvermindProvider()) {
            return Objects.nonNull(evermindMemoryClientProvider.getIfAvailable());
        }
        return handleFailure("provider", new IllegalArgumentException(
                "Unsupported memory provider: " + aiKnowledgeProperties.getMemory().getProvider()), false);
    }

    /**
     * 判断当前是否使用 mem0 长期记忆供应商。
     *
     * @return 使用 mem0 返回 true，否则返回 false
     */
    private boolean isMem0Provider() {
        return MemoryProperties.PROVIDER_MEM0.equalsIgnoreCase(aiKnowledgeProperties.getMemory().getProvider());
    }

    /**
     * 判断当前是否使用 Evermind 长期记忆供应商。
     *
     * @return 使用 Evermind 返回 true，否则返回 false
     */
    private boolean isEvermindProvider() {
        return MemoryProperties.PROVIDER_EVERMIND.equalsIgnoreCase(aiKnowledgeProperties.getMemory().getProvider());
    }

    /**
     * 处理长期记忆操作失败。
     * <p>
     * 根据 failFast 配置决定是抛出异常还是记录日志并返回降级值。
     *
     * @param action    操作名称
     * @param exception 异常
     * @param fallback  降级返回值
     * @param <T>       返回值类型
     * @return 降级值或抛出异常
     * @throws IllegalStateException 当 failFast 为 true 且异常不是 RuntimeException 时
     */
    private <T> T handleFailure(String action, Exception exception, T fallback) {
        if (aiKnowledgeProperties.getMemory().isFailFast()) {
            if (exception instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException("memory " + action + " failed", exception);
        }
        log.warn("memory {} failed: {}", action, exception.getMessage(), exception);
        return fallback;
    }

}
