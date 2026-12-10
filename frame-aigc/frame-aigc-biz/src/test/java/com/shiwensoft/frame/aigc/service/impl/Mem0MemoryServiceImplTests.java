package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.config.properties.MemoryProperties;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.service.AiMem0AssistantService;
import com.shiwensoft.frame.aigc.support.evermind.EvermindMemoryClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link Mem0MemoryServiceImpl} 单元测试。
 *
 * @author frame
 * @date 2026/06/26
 */
@ExtendWith(MockitoExtension.class)
class Mem0MemoryServiceImplTests {

    @Mock
    private ObjectProvider<AiMem0AssistantService> mem0Provider;

    @Mock
    private AiMem0AssistantService mem0Client;

    @Mock
    private ObjectProvider<EvermindMemoryClient> evermindProvider;

    @Mock
    private EvermindMemoryClient evermindClient;

    private AiKnowledgeProperties properties;

    private Mem0MemoryServiceImpl service;

    @BeforeEach
    void setUp() {
        properties = new AiKnowledgeProperties();
        properties.getMemory().setEnabled(true);
        service = new Mem0MemoryServiceImpl(mem0Provider, evermindProvider, properties);
    }

    @Test
    void rememberUsesMem0ByDefault() {
        when(mem0Provider.getIfAvailable()).thenReturn(mem0Client);
        when(mem0Provider.getObject()).thenReturn(mem0Client);

        service.remember(message(), "answer");

        verify(mem0Client).addMemory(any());
        verify(evermindClient, never()).addMemory(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void rememberUsesEvermindWhenProviderIsEvermind() {
        properties.getMemory().setProvider(MemoryProperties.PROVIDER_EVERMIND);
        properties.getMemory().getEvermind().setFlushAfterWrite(true);
        when(evermindProvider.getIfAvailable()).thenReturn(evermindClient);
        when(evermindProvider.getObject()).thenReturn(evermindClient);

        service.remember(message(), "answer");

        verify(evermindClient).addMemory("1:100", "c1", "hello", "answer");
        verify(evermindClient).flush("1:100", "c1");
        verify(mem0Client, never()).addMemory(any());
    }

    @Test
    void rememberIgnoresProviderFailureWhenFailFastIsFalse() {
        // 用 mock 模拟供应商不可用，验证 failFast=false 时异常被吞、不向上抛；
        // 全程基于 Mockito，不触达任何外部服务，预期的降级 WARN 栈已在 logback-test.xml 静默
        properties.getMemory().setProvider(MemoryProperties.PROVIDER_EVERMIND);
        properties.getMemory().setFailFast(false);
        when(evermindProvider.getIfAvailable()).thenReturn(evermindClient);
        when(evermindProvider.getObject()).thenReturn(evermindClient);
        doThrow(new IllegalStateException("down"))
                .when(evermindClient).addMemory(anyString(), anyString(), anyString(), anyString());

        service.remember(message(), "answer");

        verify(evermindClient).addMemory("1:100", "c1", "hello", "answer");
    }

    private ChatMessageDTO message() {
        ChatMessageDTO dto = new ChatMessageDTO();
        dto.setTenantId(1L);
        dto.setConversationId("c1");
        dto.setMessageKey(9L);
        dto.setDatasetId(10L);
        dto.setContent("hello");
        ChatMessageDTO.ExtDetails extDetails = new ChatMessageDTO.ExtDetails();
        extDetails.setUserId(100L);
        dto.setExtDetails(extDetails);
        return dto;
    }

}
