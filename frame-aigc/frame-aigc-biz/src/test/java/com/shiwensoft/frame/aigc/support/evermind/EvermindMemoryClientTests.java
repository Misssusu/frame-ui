package com.shiwensoft.frame.aigc.support.evermind;

import com.shiwensoft.frame.aigc.config.properties.MemoryProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * {@link EvermindMemoryClient} 单元测试。
 *
 * @author frame
 * @date 2026/06/26
 */
class EvermindMemoryClientTests {

    private final MemoryProperties properties = new MemoryProperties();

    private EvermindMemoryClient client;

    private MockRestServiceServer server;

    private void setUp(String mode) {
        properties.getEvermind().setMode(mode);
        properties.getEvermind().setBaseUrl("https://evermind.test");
        properties.getEvermind().setToken("token");
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.getEvermind().getBaseUrl())
                .defaultHeader("Authorization", "Bearer " + properties.getEvermind().getToken());
        server = MockRestServiceServer.bindTo(builder).build();
        client = new EvermindMemoryClient(builder.build(), properties);
    }

    @Test
    void cloudUsesPluralMemoryEndpoints() {
        setUp(MemoryProperties.EvermindProperties.MODE_CLOUD);
        server.expect(requestTo("https://evermind.test/api/v1/memories"))
                .andExpect(header("Authorization", "Bearer token"))
                .andExpect(content().json("""
                        {"user_id":"1:100","session_id":"c1","messages":[
                          {"role":"user","content":"hello"},
                          {"role":"assistant","content":"answer"}
                        ]}
                        """, false))
                .andRespond(withSuccess());
        server.expect(requestTo("https://evermind.test/api/v1/memories/flush"))
                .andExpect(content().json("""
                        {"user_id":"1:100","session_id":"c1"}
                        """, false))
                .andRespond(withSuccess());
        server.expect(requestTo("https://evermind.test/api/v1/memories/search"))
                .andExpect(content().json("""
                        {"query":"hello","filters":{"user_id":"1:100"},"method":"hybrid","top_k":3}
                        """, false))
                .andRespond(withSuccess("""
                        {"data":{"episodes":[{"episode":"Alice likes coffee","atomic_facts":[{"content":"Alice drinks black coffee"}]}],"profiles":[]}}
                        """, MediaType.APPLICATION_JSON));

        client.addMemory("1:100", "c1", "hello", "answer");
        client.flush("1:100", "c1");
        List<String> memories = client.searchMemory("1:100", "hello", 3);

        assertThat(memories).containsExactly("Alice likes coffee", "Alice drinks black coffee");
        server.verify();
    }

    @Test
    void ossUsesSingularMemoryEndpointsAndSenderIds() {
        setUp(MemoryProperties.EvermindProperties.MODE_OSS);
        server.expect(requestTo("https://evermind.test/api/v1/memory/add"))
                .andExpect(content().json("""
                        {"session_id":"c1","app_id":"default","project_id":"default","messages":[
                          {"sender_id":"1_100","role":"user","content":"hello"},
                          {"sender_id":"assistant","role":"assistant","content":"answer"}
                        ]}
                        """, false))
                .andRespond(withSuccess());
        server.expect(requestTo("https://evermind.test/api/v1/memory/flush"))
                .andExpect(content().json("""
                        {"session_id":"c1","app_id":"default","project_id":"default"}
                        """, false))
                .andRespond(withSuccess());
        server.expect(requestTo("https://evermind.test/api/v1/memory/search"))
                .andExpect(content().json("""
                        {"query":"hello","user_id":"1_100","app_id":"default","project_id":"default","method":"hybrid","top_k":3}
                        """, false))
                .andRespond(withSuccess("""
                        {"data":{"episodes":[{"summary":"Coffee preference"}],"profiles":[{"profile_data":{"drink":"black coffee"}}]}}
                        """, MediaType.APPLICATION_JSON));

        client.addMemory("1:100", "c1", "hello", "answer");
        client.flush("1:100", "c1");
        List<String> memories = client.searchMemory("1:100", "hello", 3);

        assertThat(memories).containsExactly("Coffee preference", "{\"drink\":\"black coffee\"}");
        server.verify();
    }

    @Test
    void localModeAliasUsesSingularMemoryEndpoints() {
        setUp(MemoryProperties.EvermindProperties.MODE_LOCAL);
        server.expect(requestTo("https://evermind.test/api/v1/memory/add")).andRespond(withSuccess());

        client.addMemory("1:100", "c1", "hello", "answer");

        server.verify();
    }

}
