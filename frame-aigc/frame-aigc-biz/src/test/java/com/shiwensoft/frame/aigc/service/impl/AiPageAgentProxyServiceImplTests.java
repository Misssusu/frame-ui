package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.AiModelService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * {@link AiPageAgentProxyServiceImpl} 单元测试。
 *
 * @author frame
 * @date 2026/07/03
 */
class AiPageAgentProxyServiceImplTests {

    @Test
    void chatCompletionsOverridesModelAndForwardsRequest() {
        AiModelService aiModelService = mock(AiModelService.class);
        AiModelEntity model = new AiModelEntity();
        model.setBaseUrl("https://llm.test/v1");
        model.setApiKey("secret");
        model.setModelName("qwen3.5-plus");
        when(aiModelService.resolveRuntimeModel("", ModelTypeEnums.CHAT)).thenReturn(model);

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AiPageAgentProxyServiceImpl service = new AiPageAgentProxyServiceImpl(aiModelService, builder);

        server.expect(requestTo("https://llm.test/v1/chat/completions"))
                .andExpect(header("Authorization", "Bearer secret"))
                .andExpect(content().json("""
                        {"model":"qwen3.5-plus","messages":[{"role":"user","content":"hi"}],"tool_choice":"required","enable_thinking":false}
                        """, false))
                .andRespond(withSuccess("""
                        {"choices":[{"message":{"tool_calls":[]}}]}
                        """, MediaType.APPLICATION_JSON));

        ResponseEntity<String> response = service.chatCompletions("""
                {"model":"page-agent-proxy","messages":[{"role":"user","content":"hi"}],"tool_choice":"required"}
                """);

        assertThat(response.getBody()).contains("\"choices\"");
        server.verify();
    }

    @Test
    void chatCompletionsReturnsOpenAiErrorWhenModelConfigMissing() {
        AiModelService aiModelService = mock(AiModelService.class);
        when(aiModelService.resolveRuntimeModel("", ModelTypeEnums.CHAT)).thenReturn(null);
        AiPageAgentProxyServiceImpl service = new AiPageAgentProxyServiceImpl(aiModelService, RestClient.builder());

        ResponseEntity<String> response = service.chatCompletions("{\"model\":\"page-agent-proxy\"}");

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).contains("\"error\"", "AiPageAgent Chat 模型配置不完整");
    }

}
