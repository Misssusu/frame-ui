package com.shiwensoft.frame.aigc.support.evermind;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.config.properties.MemoryProperties;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Evermind 长期记忆 HTTP 客户端。
 *
 * @author frame
 * @date 2026/06/26
 */
public class EvermindMemoryClient {

    /**
     * OSS 模式下 assistant 记忆消息的发送方标识。
     */
    private static final String ASSISTANT_SENDER_ID = "assistant";

    /**
     * OSS 模式 sender_id 不允许的字符，写入前统一替换为下划线。
     */
    private static final Pattern UNSAFE_USER_ID_CHARS = Pattern.compile("[^a-zA-Z0-9_.@+-]");

    /**
     * Evermind REST 客户端。
     */
    private final RestClient restClient;

    /**
     * 全局长期记忆配置。
     */
    private final MemoryProperties memoryProperties;

    /**
     * 是否为 OSS 私有化模式（含 local 别名），运行期不变，构造时计算一次。
     */
    private final boolean oss;

    /**
     * 构造 Evermind 长期记忆客户端，并根据配置的运行形态预先解析是否为 OSS 私有化模式。
     *
     * @param restClient       Evermind REST 客户端
     * @param memoryProperties 全局长期记忆配置
     */
    public EvermindMemoryClient(RestClient restClient, MemoryProperties memoryProperties) {
        this.restClient = restClient;
        this.memoryProperties = memoryProperties;
        String mode = memoryProperties.getEvermind().getMode();
        this.oss = MemoryProperties.EvermindProperties.MODE_OSS.equalsIgnoreCase(mode)
                || MemoryProperties.EvermindProperties.MODE_LOCAL.equalsIgnoreCase(mode);
    }

    /**
     * 写入一轮用户与助手对话到 Evermind。
     *
     * @param memoryUserId   长期记忆用户标识
     * @param sessionId      会话标识
     * @param userContent    用户消息内容
     * @param assistantAnswer 助手回复内容
     */
    public void addMemory(String memoryUserId, String sessionId, String userContent, String assistantAnswer) {
        restClient.post()
                .uri(path("/api/v1/memories", "/api/v1/memory/add"))
                .body(addBody(memoryUserId, sessionId, userContent, assistantAnswer))
                .retrieve()
                .toBodilessEntity();
    }

    /**
     * 触发 Evermind 对指定会话执行记忆抽取。
     *
     * @param memoryUserId 长期记忆用户标识，Cloud 模式使用
     * @param sessionId    会话标识
     */
    public void flush(String memoryUserId, String sessionId) {
        restClient.post()
                .uri(path("/api/v1/memories/flush", "/api/v1/memory/flush"))
                .body(flushBody(memoryUserId, sessionId))
                .retrieve()
                .toBodilessEntity();
    }

    /**
     * 检索当前用户的 Evermind 长期记忆文本。
     *
     * @param memoryUserId 长期记忆用户标识
     * @param query        搜索查询文本
     * @param topK         最多返回条数
     * @return 记忆文本列表，无结果时返回空列表
     */
    public List<String> searchMemory(String memoryUserId, String query, int topK) {
        String response = restClient.post()
                .uri(path("/api/v1/memories/search", "/api/v1/memory/search"))
                .body(searchBody(memoryUserId, query, topK))
                .retrieve()
                .body(String.class);
        return extractMemoryTexts(response);
    }

    private String path(String cloudPath, String ossPath) {
        return oss ? ossPath : cloudPath;
    }

    private Map<String, Object> addBody(String memoryUserId, String sessionId, String userContent,
            String assistantAnswer) {
        long now = System.currentTimeMillis();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("session_id", sessionId);

        String evermindUserId = evermindUserId(memoryUserId);
        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(message(evermindUserId, "user", now, userContent));
        messages.add(message(oss ? ASSISTANT_SENDER_ID : null, "assistant", now + 1000, assistantAnswer));

        if (oss) {
            putOssScope(body);
        }
        else {
            body.put("user_id", memoryUserId);
        }
        body.put("messages", messages);
        return body;
    }

    private Map<String, Object> message(String senderId, String role, long timestamp, String content) {
        Map<String, Object> message = new LinkedHashMap<>();
        if (oss && StrUtil.isNotBlank(senderId)) {
            message.put("sender_id", senderId);
        }
        message.put("role", role);
        message.put("timestamp", timestamp);
        message.put("content", content);
        return message;
    }

    private Map<String, Object> flushBody(String memoryUserId, String sessionId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("session_id", sessionId);
        if (oss) {
            putOssScope(body);
        }
        else {
            body.put("user_id", memoryUserId);
        }
        return body;
    }

    private Map<String, Object> searchBody(String memoryUserId, String query, int topK) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("query", query);
        body.put("method", memoryProperties.getEvermind().getMethod());
        body.put("top_k", topK);
        if (oss) {
            body.put("user_id", evermindUserId(memoryUserId));
            putOssScope(body);
        }
        else {
            body.put("filters", Map.of("user_id", memoryUserId));
            body.put("memory_types", List.of("episodic_memory", "profile"));
        }
        return body;
    }

    /**
     * 写入 OSS 私有化模式的应用与项目标识。
     *
     * @param body 请求体
     */
    private void putOssScope(Map<String, Object> body) {
        body.put("app_id", memoryProperties.getEvermind().getAppId());
        body.put("project_id", memoryProperties.getEvermind().getProjectId());
    }

    private String evermindUserId(String memoryUserId) {
        if (!oss) {
            return memoryUserId;
        }
        return UNSAFE_USER_ID_CHARS.matcher(memoryUserId).replaceAll("_");
    }

    private List<String> extractMemoryTexts(String response) {
        if (StrUtil.isBlank(response)) {
            return List.of();
        }
        List<String> texts = new ArrayList<>();
        JSONObject root = JSONUtil.parseObj(response);
        JSONObject data = root.getJSONObject("data");
        if (data != null) {
            collectEpisodes(texts, data.getJSONArray("episodes"));
            collectProfiles(texts, data.getJSONArray("profiles"));
            collectResults(texts, data.getJSONArray("results"));
        }
        collectResults(texts, root.getJSONArray("results"));
        return texts;
    }

    private void collectEpisodes(List<String> texts, JSONArray episodes) {
        if (episodes == null) {
            return;
        }
        for (int i = 0; i < episodes.size(); i++) {
            JSONObject episode = episodes.getJSONObject(i);
            addText(texts, firstText(episode, "episode", "summary"));
            JSONArray atomicFacts = episode.getJSONArray("atomic_facts");
            if (atomicFacts != null) {
                for (int j = 0; j < atomicFacts.size(); j++) {
                    addText(texts, atomicFacts.getJSONObject(j).getStr("content"));
                }
            }
        }
    }

    private void collectProfiles(List<String> texts, JSONArray profiles) {
        if (profiles == null) {
            return;
        }
        for (int i = 0; i < profiles.size(); i++) {
            JSONObject profileData = profiles.getJSONObject(i).getJSONObject("profile_data");
            if (profileData != null && !profileData.isEmpty()) {
                addText(texts, profileData.toString());
            }
        }
    }

    private void collectResults(List<String> texts, JSONArray results) {
        if (results == null) {
            return;
        }
        for (int i = 0; i < results.size(); i++) {
            addText(texts, firstText(results.getJSONObject(i), "memory", "text", "episode", "summary"));
        }
    }

    private String firstText(JSONObject node, String... fields) {
        for (String field : fields) {
            String text = node.getStr(field);
            if (StrUtil.isNotBlank(text)) {
                return text;
            }
        }
        return StrUtil.EMPTY;
    }

    private void addText(List<String> texts, String text) {
        if (StrUtil.isNotBlank(text)) {
            texts.add(text);
        }
    }

}
